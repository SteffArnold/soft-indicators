package com.softindicators;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.google.inject.Provides;
import java.awt.Color;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.inject.Inject;
import javax.swing.SwingUtilities;
import lombok.Getter;
import lombok.Value;
import lombok.extern.slf4j.Slf4j;
import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.KeyCode;
import net.runelite.api.MenuAction;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.Player;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.clan.ClanChannel;
import net.runelite.api.clan.ClanChannelMember;
import net.runelite.api.clan.ClanID;
import net.runelite.api.coords.WorldPoint;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuEntryAdded;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.game.chatbox.ChatboxPanelManager;
import net.runelite.client.party.PartyMember;
import net.runelite.client.party.PartyService;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.components.colorpicker.ColorPickerManager;
import net.runelite.client.ui.components.colorpicker.RuneliteColorPicker;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.client.util.ColorUtil;
import net.runelite.client.util.Text;

@Slf4j
@PluginDescriptor(
	name = "Soft Indicators",
	description = "NPC, player, hover and ground tiles in one plugin - soft, rounded and unobtrusive",
	tags = {"npc", "player", "party", "tile", "ground", "marker", "true", "hover", "highlight"}
)
public class SoftIndicatorsPlugin extends Plugin
{
	private static final String GROUP = SoftIndicatorsConfig.GROUP;
	private static final String NPC_INDICATORS_GROUP = "npcindicators";
	private static final String GROUND_MARKERS_GROUP = "groundMarker";
	private static final String REGION_PREFIX = "region_";
	private static final Type MARKER_LIST = new TypeToken<List<TileMarker>>() {}.getType();

	/** Marker prepared for rendering: real world position (also inside instances). */
	@Value
	static class RenderMarker
	{
		WorldPoint point;
		Color color;   // null = default color
		String label;
		Integer group; // null = single tile
	}

	@Inject private Client client;
	@Inject private ClientThread clientThread;
	@Inject private ConfigManager configManager;
	@Inject private SoftIndicatorsConfig config;
	@Inject private OverlayManager overlayManager;
	@Inject private SoftIndicatorsOverlay overlay;
	@Inject private PartyService partyService;
	@Inject private ChatboxPanelManager chatboxPanelManager;
	@Inject private ColorPickerManager colorPickerManager;
	@Inject private Gson gson;

	/** NPC name patterns in lower case. */
	@Getter private volatile List<String> npcPatterns = Collections.emptyList();
	@Getter private volatile List<RenderMarker> markers = Collections.emptyList();

	@Provides
	SoftIndicatorsConfig provideConfig(ConfigManager configManager)
	{
		return configManager.getConfig(SoftIndicatorsConfig.class);
	}

	// =====================================================================
	// Lifecycle
	// =====================================================================

	@Override
	protected void startUp()
	{
		// First start: take over the list from NPC Indicators.
		if (configManager.getConfiguration(GROUP, "npcList") == null)
		{
			String old = configManager.getConfiguration(NPC_INDICATORS_GROUP, "npcToHighlight");
			if (old != null && !old.isEmpty())
			{
				configManager.setConfiguration(GROUP, "npcList", old);
			}
		}
		rebuildNpcPatterns();
		overlayManager.add(overlay);
		clientThread.invokeLater(this::loadMarkers);
	}

	@Override
	protected void shutDown()
	{
		overlayManager.remove(overlay);
		npcPatterns = Collections.emptyList();
		markers = Collections.emptyList();
	}

	@Subscribe
	public void onGameStateChanged(GameStateChanged e)
	{
		if (e.getGameState() == GameState.LOGGED_IN)
		{
			loadMarkers();
		}
	}

	@Subscribe
	public void onConfigChanged(ConfigChanged e)
	{
		if (!GROUP.equals(e.getGroup()))
		{
			return;
		}
		final String key = e.getKey();
		if ("npcList".equals(key))
		{
			rebuildNpcPatterns();
			return;
		}
		if (!"true".equals(e.getNewValue()))
		{
			return;
		}
		Runnable action;
		switch (key)
		{
			case "actionImportGroundMarkers":
				action = this::importFromGroundMarkers;
				break;
			case "actionExport":
				action = this::exportLoadedRegions;
				break;
			case "actionImport":
				action = this::importFromClipboard;
				break;
			case "actionClear":
				action = this::clearLoadedRegions;
				break;
			default:
				return;
		}
		configManager.setConfiguration(GROUP, key, false);
		clientThread.invokeLater(action);
	}

	private void rebuildNpcPatterns()
	{
		List<String> list = new ArrayList<>();
		for (String part : config.npcList().split(","))
		{
			String p = part.trim().toLowerCase();
			if (!p.isEmpty())
			{
				list.add(p);
			}
		}
		npcPatterns = list;
	}

	// =====================================================================
	// Player colors (used by overlay and menu)
	// =====================================================================

	/** Names of RuneLite party and Group Ironman members, standardized. */
	Set<String> groupNames()
	{
		Set<String> names = new HashSet<>();
		if (!config.groupTiles())
		{
			return names;
		}
		if (partyService.isInParty())
		{
			for (PartyMember m : partyService.getMembers())
			{
				if (m.getDisplayName() != null)
				{
					names.add(Text.standardize(m.getDisplayName()));
				}
			}
		}
		ClanChannel gim = client.getClanChannel(ClanID.GROUP_IRONMAN);
		if (gim != null)
		{
			for (ClanChannelMember m : gim.getMembers())
			{
				names.add(Text.standardize(m.getName()));
			}
		}
		return names;
	}

	boolean inInstance()
	{
		return client.isInInstancedRegion();
	}

	/** Color for another player, or null. Priority: group > friends > clan. Own player is handled separately. */
	Color playerColor(Player p, Set<String> group, boolean instance)
	{
		if (p == client.getLocalPlayer() || p.getName() == null)
		{
			return null;
		}
		if (config.groupTiles() && (group.contains(Text.standardize(p.getName())) || (instance && config.groupInInstances())))
		{
			return config.groupColor();
		}
		if (config.friendTiles() && p.isFriend())
		{
			return config.friendColor();
		}
		if (config.clanTiles() && (p.isClanMember() || p.isFriendsChatMember()))
		{
			return config.clanColor();
		}
		return null;
	}

	// =====================================================================
	// Right-click menu
	// =====================================================================

	@Subscribe
	public void onMenuEntryAdded(MenuEntryAdded e)
	{
		final MenuEntry entry = e.getMenuEntry();

		if (config.colorizeMenu())
		{
			Player p = entry.getPlayer();
			if (p != null)
			{
				Color c = playerColor(p, groupNames(), inInstance());
				if (c != null)
				{
					entry.setTarget(recolor(entry.getTarget(), c));
				}
			}
		}

		if (!client.isKeyPressed(KeyCode.KC_SHIFT))
		{
			return;
		}

		if (config.npcTagMenu() && e.getType() == MenuAction.EXAMINE_NPC.getId())
		{
			NPC npc = entry.getNpc();
			if (npc != null && npc.getName() != null)
			{
				final String name = npc.getName();
				addMenuEntry(isNpcInList(name) ? "Untag" : "Tag", e.getTarget(), () -> toggleNpc(name));
			}
		}

		if (config.groundMenu() && e.getType() == MenuAction.WALK.getId())
		{
			addTileEntries();
		}
	}

	private void addMenuEntry(String option, String target, Runnable action)
	{
		client.createMenuEntry(-1)
			.setOption(option)
			.setTarget(target)
			.setType(MenuAction.RUNELITE)
			.onClick(me -> action.run());
	}

	private static String recolor(String target, Color c)
	{
		String tag = ColorUtil.colorTag(c);
		if (target.startsWith("<col="))
		{
			int end = target.indexOf('>');
			if (end > 0)
			{
				return tag + target.substring(end + 1);
			}
		}
		return tag + target;
	}

	// ---------- NPC list ----------

	private boolean isNpcInList(String name)
	{
		String n = name.toLowerCase();
		return npcPatterns.stream().anyMatch(n::equals);
	}

	private void toggleNpc(String name)
	{
		List<String> list = new ArrayList<>();
		boolean removed = false;
		for (String part : config.npcList().split(","))
		{
			String p = part.trim();
			if (p.isEmpty())
			{
				continue;
			}
			if (p.equalsIgnoreCase(name))
			{
				removed = true;
				continue;
			}
			list.add(p);
		}
		if (!removed)
		{
			list.add(name);
		}
		configManager.setConfiguration(GROUP, "npcList", String.join(",", list));
	}

	// ---------- Ground tiles ----------

	private void addTileEntries()
	{
		WorldView wv = client.getTopLevelWorldView();
		Tile tile = wv == null ? null : wv.getSelectedSceneTile();
		if (tile == null)
		{
			return;
		}
		// Inside instances the template position is stored, so markers return on the next visit.
		final WorldPoint wp = WorldPoint.fromLocalInstance(client, tile.getLocalLocation());
		if (wp == null)
		{
			return;
		}
		final TileMarker existing = findMarker(wp);
		final Color shown = existing != null && existing.getColor() != null ? existing.getColor() : config.groundMarkerColor();
		final String target = ColorUtil.wrapWithColorTag("Tile", shown);

		if (existing == null)
		{
			addMenuEntry("Mark", target, () -> updateMarker(wp, true, m -> {}));
			return;
		}

		// Last added = top of the menu
		addMenuEntry("Unmark", target, () -> removeMarker(wp));
		if (existing.getGroup() != null)
		{
			addMenuEntry("Unlink", target, () -> updateMarker(wp, false, m -> m.setGroup(null)));
		}
		if (hasUnlinkedNeighbour(wp, existing))
		{
			addMenuEntry("Link adjacent", target, () -> linkAdjacent(wp));
		}
		addMenuEntry("Color", target, () -> pickColor(wp, shown));
		addMenuEntry("Label", target, () -> editLabel(wp, existing.getLabel()));
	}

	private static List<WorldPoint> neighbours(WorldPoint wp)
	{
		List<WorldPoint> list = new ArrayList<>(4);
		list.add(wp.dx(1));
		list.add(wp.dx(-1));
		list.add(wp.dy(1));
		list.add(wp.dy(-1));
		return list;
	}

	private boolean hasUnlinkedNeighbour(WorldPoint wp, TileMarker me)
	{
		for (WorldPoint n : neighbours(wp))
		{
			TileMarker m = findMarker(n);
			if (m != null && (me.getGroup() == null || !me.getGroup().equals(m.getGroup())))
			{
				return true;
			}
		}
		return false;
	}

	/**
	 * Joins this tile, all marked orthogonal neighbours and every tile already linked to them
	 * into one group. The whole group takes the color of the clicked tile.
	 */
	private void linkAdjacent(WorldPoint wp)
	{
		TileMarker me = findMarker(wp);
		if (me == null)
		{
			return;
		}
		final int gid = me.getGroup() != null ? me.getGroup() : ThreadLocalRandom.current().nextInt(1, Integer.MAX_VALUE);
		final Color color = me.getColor();

		Set<TileMarker> direct = new HashSet<>();
		direct.add(key(wp));
		Set<Integer> mergedGroups = new HashSet<>();
		Set<Integer> regions = new HashSet<>(loadedRegions());
		regions.add(wp.getRegionID());

		for (WorldPoint n : neighbours(wp))
		{
			TileMarker m = findMarker(n);
			if (m == null)
			{
				continue;
			}
			regions.add(n.getRegionID());
			direct.add(key(n));
			if (m.getGroup() != null)
			{
				mergedGroups.add(m.getGroup());
			}
		}

		editMarkers(regions,
			m -> direct.stream().anyMatch(m::sameTile) || (m.getGroup() != null && mergedGroups.contains(m.getGroup())),
			m ->
			{
				m.setGroup(gid);
				m.setColor(color);
			});
	}

	private void editLabel(WorldPoint wp, String current)
	{
		chatboxPanelManager.openTextInput("Tile label (empty = remove)")
			.value(current == null ? "" : current)
			.onDone((Consumer<String>) input -> clientThread.invoke(() ->
				updateMarker(wp, false, m -> m.setLabel(input == null || input.trim().isEmpty() ? null : input.trim()))))
			.build();
	}

	/** Color picker; for linked tiles the whole group gets the new color. */
	private void pickColor(WorldPoint wp, Color current)
	{
		SwingUtilities.invokeLater(() ->
		{
			RuneliteColorPicker picker = colorPickerManager.create(
				SwingUtilities.windowForComponent(client.getCanvas()), current, "Tile color", false);
			picker.setOnClose(c -> clientThread.invoke(() ->
			{
				TileMarker me = findMarker(wp);
				if (me == null)
				{
					return;
				}
				final TileMarker k = key(wp);
				final Integer gid = me.getGroup();
				Set<Integer> regions = new HashSet<>(loadedRegions());
				regions.add(wp.getRegionID());
				editMarkers(regions, m -> m.sameTile(k) || (gid != null && gid.equals(m.getGroup())), m -> m.setColor(c));
			}));
			picker.setVisible(true);
		});
	}

	// =====================================================================
	// Storage (per region, JSON like Ground Markers)
	// =====================================================================

	private List<TileMarker> getRegion(int regionId)
	{
		return parse(configManager.getConfiguration(GROUP, REGION_PREFIX + regionId));
	}

	private void saveRegion(int regionId, List<TileMarker> list)
	{
		if (list.isEmpty())
		{
			configManager.unsetConfiguration(GROUP, REGION_PREFIX + regionId);
		}
		else
		{
			configManager.setConfiguration(GROUP, REGION_PREFIX + regionId, gson.toJson(list));
		}
	}

	private List<TileMarker> parse(String json)
	{
		if (json == null || json.trim().isEmpty())
		{
			return new ArrayList<>();
		}
		try
		{
			List<TileMarker> list = gson.fromJson(json, MARKER_LIST);
			return list == null ? new ArrayList<>() : new ArrayList<>(list);
		}
		catch (Exception ex)
		{
			log.warn("Could not read markers", ex);
			return new ArrayList<>();
		}
	}

	private static TileMarker key(WorldPoint wp)
	{
		return new TileMarker(wp.getRegionID(), wp.getRegionX(), wp.getRegionY(), wp.getPlane(), null, null, null);
	}

	private List<Integer> loadedRegions()
	{
		List<Integer> list = new ArrayList<>();
		WorldView wv = client.getTopLevelWorldView();
		if (wv != null && wv.getMapRegions() != null)
		{
			for (int r : wv.getMapRegions())
			{
				list.add(r);
			}
		}
		return list;
	}

	private TileMarker findMarker(WorldPoint wp)
	{
		TileMarker k = key(wp);
		for (TileMarker m : getRegion(k.getRegionId()))
		{
			if (m.sameTile(k))
			{
				return m;
			}
		}
		return null;
	}

	/** Applies a change to all matching markers in the given regions, saves and reloads. */
	private void editMarkers(Collection<Integer> regions, Predicate<TileMarker> match, Consumer<TileMarker> change)
	{
		for (int region : regions)
		{
			List<TileMarker> list = getRegion(region);
			boolean changed = false;
			for (TileMarker m : list)
			{
				if (match.test(m))
				{
					change.accept(m);
					changed = true;
				}
			}
			if (changed)
			{
				saveRegion(region, list);
			}
		}
		loadMarkers();
	}

	private void updateMarker(WorldPoint wp, boolean create, Consumer<TileMarker> change)
	{
		TileMarker k = key(wp);
		List<TileMarker> list = getRegion(k.getRegionId());
		TileMarker target = list.stream().filter(m -> m.sameTile(k)).findFirst().orElse(null);
		if (target == null)
		{
			if (!create)
			{
				return;
			}
			target = k;
			list.add(target);
		}
		change.accept(target);
		saveRegion(k.getRegionId(), list);
		loadMarkers();
	}

	private void removeMarker(WorldPoint wp)
	{
		TileMarker k = key(wp);
		List<TileMarker> list = getRegion(k.getRegionId());
		list.removeIf(m -> m.sameTile(k));
		saveRegion(k.getRegionId(), list);
		loadMarkers();
	}

	/** Loads the markers of all loaded regions. Client thread. */
	private void loadMarkers()
	{
		if (client.getGameState() != GameState.LOGGED_IN)
		{
			markers = Collections.emptyList();
			return;
		}
		WorldView wv = client.getTopLevelWorldView();
		if (wv == null)
		{
			return;
		}
		List<RenderMarker> out = new ArrayList<>();
		for (int region : loadedRegions())
		{
			for (TileMarker m : getRegion(region))
			{
				WorldPoint wp = WorldPoint.fromRegion(m.getRegionId(), m.getRegionX(), m.getRegionY(), m.getZ());
				for (WorldPoint inst : WorldPoint.toLocalInstance(wv, wp))
				{
					out.add(new RenderMarker(inst, m.getColor(), m.getLabel(), m.getGroup()));
				}
			}
		}
		markers = out;
	}

	// =====================================================================
	// Import / Export / Clear
	// =====================================================================

	private int merge(List<TileMarker> incoming)
	{
		Map<Integer, List<TileMarker>> byRegion = new HashMap<>();
		for (TileMarker m : incoming)
		{
			byRegion.computeIfAbsent(m.getRegionId(), r -> new ArrayList<>()).add(m);
		}
		int added = 0;
		for (Map.Entry<Integer, List<TileMarker>> e : byRegion.entrySet())
		{
			List<TileMarker> list = getRegion(e.getKey());
			for (TileMarker m : e.getValue())
			{
				if (list.stream().noneMatch(x -> x.sameTile(m)))
				{
					list.add(m);
					added++;
				}
			}
			saveRegion(e.getKey(), list);
		}
		loadMarkers();
		return added;
	}

	private void importFromGroundMarkers()
	{
		List<TileMarker> all = new ArrayList<>();
		String prefix = GROUND_MARKERS_GROUP + "." + REGION_PREFIX;
		for (String fullKey : configManager.getConfigurationKeys(prefix))
		{
			String key = fullKey.substring(GROUND_MARKERS_GROUP.length() + 1);
			all.addAll(parse(configManager.getConfiguration(GROUND_MARKERS_GROUP, key)));
		}
		chat(merge(all) + " markers imported from Ground Markers.");
	}

	private void exportLoadedRegions()
	{
		List<TileMarker> all = new ArrayList<>();
		for (int region : loadedRegions())
		{
			all.addAll(getRegion(region));
		}
		if (all.isEmpty())
		{
			chat("No markers in this area.");
			return;
		}
		Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(gson.toJson(all)), null);
		chat(all.size() + " markers copied to clipboard.");
	}

	private void importFromClipboard()
	{
		String data;
		try
		{
			data = (String) Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
		}
		catch (Exception ex)
		{
			chat("Could not read the clipboard.");
			return;
		}
		List<TileMarker> list = parse(data);
		if (list.isEmpty())
		{
			chat("No valid markers in the clipboard.");
			return;
		}
		chat(merge(list) + " markers imported.");
	}

	private void clearLoadedRegions()
	{
		int removed = 0;
		for (int region : loadedRegions())
		{
			removed += getRegion(region).size();
			configManager.unsetConfiguration(GROUP, REGION_PREFIX + region);
		}
		loadMarkers();
		chat(removed + " markers deleted in this area.");
	}

	private void chat(String msg)
	{
		client.addChatMessage(ChatMessageType.GAMEMESSAGE, "",
			ColorUtil.wrapWithColorTag("[Soft Indicators] ", new Color(255, 205, 90)) + msg, null);
	}
}
