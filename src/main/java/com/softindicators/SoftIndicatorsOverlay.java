package com.softindicators;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.inject.Inject;
import net.runelite.api.Actor;
import net.runelite.api.Client;
import net.runelite.api.NPC;
import net.runelite.api.NPCComposition;
import net.runelite.api.Perspective;
import net.runelite.api.Player;
import net.runelite.api.Point;
import net.runelite.api.Tile;
import net.runelite.api.WorldView;
import net.runelite.api.coords.LocalPoint;
import net.runelite.api.coords.WorldPoint;
import net.runelite.client.ui.FontManager;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;
import net.runelite.client.ui.overlay.OverlayUtil;
import net.runelite.client.util.Text;
import net.runelite.client.util.WildcardMatcher;

class SoftIndicatorsOverlay extends Overlay
{
	private static final int SEGMENTS = 48;      // points per full shape (12 per corner)
	private static final int CORNER_STEPS = 12;  // points per corner arc in linked shapes
	private static final int TILE = Perspective.LOCAL_TILE_SIZE; // 128 local units per tile

	private final Client client;
	private final SoftIndicatorsPlugin plugin;
	private final SoftIndicatorsConfig config;

	private Font cachedFont;
	private String cachedFontKey;

	/** Centre-based shape: one tile or an NxN NPC. */
	private static final class Ring
	{
		final int x;
		final int y;
		final LocalPoint heightRef;
		final int size;
		final Color color;

		Ring(int x, int y, LocalPoint heightRef, int size, Color color)
		{
			this.x = x;
			this.y = y;
			this.heightRef = heightRef;
			this.size = size;
			this.color = color;
		}
	}

	/** Several linked ground tiles drawn as one outline. */
	private static final class Group
	{
		final List<WorldPoint> cells = new ArrayList<>();
		Color color;
	}

	private static final class Label
	{
		final LocalPoint ground; // ground label ...
		final Actor actor;       // ... or name above an NPC
		final String text;
		final Color color;

		Label(LocalPoint ground, Actor actor, String text, Color color)
		{
			this.ground = ground;
			this.actor = actor;
			this.text = text;
			this.color = color;
		}
	}

	@Inject
	SoftIndicatorsOverlay(Client client, SoftIndicatorsPlugin plugin, SoftIndicatorsConfig config)
	{
		this.client = client;
		this.plugin = plugin;
		this.config = config;
		setPosition(OverlayPosition.DYNAMIC);
		setLayer(OverlayLayer.ABOVE_SCENE);
		setPriority(Overlay.PRIORITY_LOW);
	}

	@Override
	public Dimension render(Graphics2D g)
	{
		WorldView wv = client.getTopLevelWorldView();
		if (wv == null)
		{
			return null;
		}
		final int plane = wv.getPlane();
		final Player local = client.getLocalPlayer();

		List<Ring> tiles = new ArrayList<>();
		List<Group> groups = new ArrayList<>();
		List<Ring> actors = new ArrayList<>();
		List<Label> labels = new ArrayList<>();

		collectGroundMarkers(wv, plane, tiles, groups, labels);
		collectPlayerTiles(wv, local, tiles, actors, labels);
		collectNpcs(wv, tiles, actors, labels);
		collectOtherPlayers(wv, actors, labels);

		if (tiles.isEmpty() && groups.isEmpty() && actors.isEmpty() && labels.isEmpty())
		{
			return null;
		}

		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

		final Shape oldClip = g.getClip();
		Area covered = null; // drawing area minus character silhouettes
		if (config.coverMarkings() || config.coverLabels())
		{
			Area mask = actorMask(wv);
			if (!mask.isEmpty())
			{
				covered = new Area(oldClip != null
					? oldClip
					: new Rectangle(0, 0, client.getCanvasWidth(), client.getCanvasHeight()));
				covered.subtract(mask);
			}
		}

		// Markings: tiles and linked groups first, rings under characters on top
		if (covered != null && config.coverMarkings())
		{
			g.setClip(covered);
		}
		for (Group grp : groups)
		{
			Shape s = buildGroupShape(grp.cells, wv, plane);
			if (s != null)
			{
				paint(g, s, grp.color);
			}
		}
		for (Ring r : tiles)
		{
			paintRing(g, r, plane);
		}
		for (Ring r : actors)
		{
			paintRing(g, r, plane);
		}

		// Labels
		g.setFont(labelFont());
		g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
		for (Label l : labels)
		{
			boolean ground = l.actor == null;
			g.setClip(ground && covered != null && config.coverLabels() ? covered : oldClip);
			Point p = ground
				? Perspective.getCanvasTextLocation(client, g, l.ground, l.text, 0)
				: l.actor.getCanvasTextLocation(g, l.text, l.actor.getLogicalHeight() + 40);
			if (p != null)
			{
				OverlayUtil.renderTextLocation(g, p, l.text, opaque(l.color));
			}
		}

		g.setClip(oldClip);
		return null;
	}

	// =====================================================================
	// Collecting
	// =====================================================================

	private void collectGroundMarkers(WorldView wv, int plane, List<Ring> tiles, List<Group> groups, List<Label> labels)
	{
		if (!config.groundMarkers())
		{
			return;
		}
		Map<Integer, Group> byId = new LinkedHashMap<>();
		for (SoftIndicatorsPlugin.RenderMarker m : plugin.getMarkers())
		{
			WorldPoint wp = m.getPoint();
			if (wp.getPlane() != plane)
			{
				continue;
			}
			LocalPoint lp = LocalPoint.fromWorld(wv, wp);
			if (lp == null)
			{
				continue;
			}
			Color c = m.getColor() != null ? m.getColor() : config.groundMarkerColor();
			if (m.getGroup() == null)
			{
				tiles.add(tileRing(lp, c));
			}
			else
			{
				Group grp = byId.computeIfAbsent(m.getGroup(), id -> new Group());
				grp.cells.add(wp);
				if (grp.color == null)
				{
					grp.color = c;
				}
			}
			if (config.groundLabels() && m.getLabel() != null && !m.getLabel().isEmpty())
			{
				labels.add(new Label(lp, null, m.getLabel(), c));
			}
		}
		// A "group" of one tile (e.g. after removing its neighbours) is just a normal tile
		for (Group grp : byId.values())
		{
			if (grp.cells.size() == 1)
			{
				LocalPoint lp = LocalPoint.fromWorld(wv, grp.cells.get(0));
				if (lp != null)
				{
					tiles.add(tileRing(lp, grp.color));
				}
			}
			else
			{
				groups.add(grp);
			}
		}
	}

	private void collectPlayerTiles(WorldView wv, Player local, List<Ring> tiles, List<Ring> actors, List<Label> labels)
	{
		if (config.hoverTile())
		{
			Tile hovered = wv.getSelectedSceneTile();
			if (hovered != null && hovered.getLocalLocation() != null)
			{
				tiles.add(tileRing(hovered.getLocalLocation(), config.hoverTileColor()));
			}
		}
		if (config.destinationTile())
		{
			LocalPoint dest = client.getLocalDestinationLocation();
			if (dest != null)
			{
				tiles.add(tileRing(dest, config.destinationTileColor()));
			}
		}
		if (local == null)
		{
			return;
		}
		if (config.trueTile())
		{
			LocalPoint lp = LocalPoint.fromWorld(wv, local.getWorldLocation());
			if (lp != null)
			{
				tiles.add(tileRing(lp, config.trueTileColor()));
			}
		}
		if (config.ownTile())
		{
			LocalPoint lp = local.getLocalLocation();
			if (lp != null)
			{
				actors.add(new Ring(lp.getX(), lp.getY(), lp, 1, config.ownTileColor()));
			}
		}
		if (config.ownName() && local.getName() != null)
		{
			labels.add(new Label(null, local, cleanName(local.getName()), config.ownTileColor()));
		}
	}

	private void collectNpcs(WorldView wv, List<Ring> tiles, List<Ring> out, List<Label> labels)
	{
		List<String> patterns = plugin.getNpcPatterns();
		if (!config.npcTiles() || patterns.isEmpty())
		{
			return;
		}
		for (NPC npc : wv.npcs())
		{
			if (npc == null || npc.getName() == null)
			{
				continue;
			}
			NPCComposition comp = npc.getComposition();
			if (config.ignorePets() && comp != null && comp.isFollower())
			{
				continue;
			}
			if (config.ignoreDeadNpcs() && npc.isDead())
			{
				continue;
			}
			if (!matchesAny(patterns, npc.getName().toLowerCase()))
			{
				continue;
			}
			int size = comp != null ? comp.getSize() : 1;
			LocalPoint lp = npc.getLocalLocation();
			if (lp != null)
			{
				out.add(new Ring(lp.getX(), lp.getY(), lp, size, config.npcColor()));
			}
			if (config.npcTrueTile())
			{
				Ring t = npcTrueTile(wv, npc, size, config.npcTrueTileColor());
				if (t != null)
				{
					tiles.add(t);
				}
			}
			if (config.npcNames())
			{
				labels.add(new Label(null, npc, npc.getName(), config.npcColor()));
			}
		}
	}

	private void collectOtherPlayers(WorldView wv, List<Ring> out, List<Label> labels)
	{
		if (!config.groupTiles() && !config.friendTiles() && !config.clanTiles())
		{
			return;
		}
		Set<String> group = plugin.groupNames();
		boolean instance = plugin.inInstance();
		for (Player p : wv.players())
		{
			if (p == null)
			{
				continue;
			}
			Color c = plugin.playerColor(p, group, instance);
			LocalPoint lp = p.getLocalLocation();
			if (c != null && lp != null)
			{
				out.add(new Ring(lp.getX(), lp.getY(), lp, 1, c));
				if (config.playerNames())
				{
					labels.add(new Label(null, p, cleanName(p.getName()), c));
				}
			}
		}
	}

	private Ring tileRing(LocalPoint lp, Color c)
	{
		return new Ring(lp.getX(), lp.getY(), lp, 1, c);
	}

	/** Server position = south-west tile of the NPC -> shape centred on its whole area. */
	private Ring npcTrueTile(WorldView wv, NPC npc, int size, Color c)
	{
		LocalPoint sw = LocalPoint.fromWorld(wv, npc.getWorldLocation());
		if (sw == null)
		{
			return null;
		}
		int off = (size - 1) * TILE / 2;
		return new Ring(sw.getX() + off, sw.getY() + off, sw, size, c);
	}

	private static boolean matchesAny(List<String> patterns, String name)
	{
		for (String p : patterns)
		{
			if (WildcardMatcher.matches(p, name))
			{
				return true;
			}
		}
		return false;
	}

	private static String cleanName(String name)
	{
		return Text.removeTags(name).replace('\u00A0', ' ');
	}

	/** RuneScape pixel font, or a smooth system font (cached, rebuilt when the settings change). */
	private Font labelFont()
	{
		if (config.labelFont() == LabelFont.RUNESCAPE)
		{
			return FontManager.getRunescapeSmallFont();
		}
		String family = config.customFont().trim();
		if (family.isEmpty())
		{
			family = "Segoe UI";
		}
		int style = config.labelBold() ? Font.BOLD : Font.PLAIN;
		String key = family + "|" + style + "|" + config.labelFontSize();
		if (!key.equals(cachedFontKey))
		{
			// Unknown font names fall back to Java's default sans-serif font
			cachedFont = new Font(family, style, config.labelFontSize());
			cachedFontKey = key;
		}
		return cachedFont;
	}

	// =====================================================================
	// Geometry
	// =====================================================================

	/** Gap between the shape and the tile edge, in local units. Same for every size. */
	private double inset()
	{
		return (1.0 - config.size() / 100.0) * TILE / 2.0;
	}

	/**
	 * Centre-based shape for one tile or an NxN NPC.
	 * Take the single-tile shape (radius R) and push each quarter (H - R) out into its corner:
	 * 1x1 -> the shape itself, NxN -> rectangle with the same corner rounding.
	 */
	private Shape buildRingShape(Ring r, int plane)
	{
		final double inset = inset();
		final double cornerR = TILE / 2.0 - inset;
		final double shift = Math.max(0, r.size * TILE / 2.0 - inset - cornerR);
		final double e = 2.0 / config.singleTileShape().getExponent();
		final int z = Perspective.getTileHeight(client, r.heightRef, plane);

		final int perCorner = SEGMENTS / 4;
		final int[][] quadrant = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};
		Path2D.Double path = new Path2D.Double();
		boolean first = true;
		for (int q = 0; q < 4; q++)
		{
			for (int j = 0; j <= perCorner; j++)
			{
				double a = Math.PI / 2 * (q + (double) j / perCorner);
				double dx = quadrant[q][0] * (Math.pow(Math.abs(Math.cos(a)), e) * cornerR + shift);
				double dy = quadrant[q][1] * (Math.pow(Math.abs(Math.sin(a)), e) * cornerR + shift);
				Point p = Perspective.localToCanvas(client, r.x + (int) Math.round(dx), r.y + (int) Math.round(dy), z);
				if (p == null)
				{
					return null;
				}
				if (first)
				{
					path.moveTo(p.getX(), p.getY());
					first = false;
				}
				else
				{
					path.lineTo(p.getX(), p.getY());
				}
			}
		}
		path.closePath();
		return path;
	}

	/** Outline of several linked tiles, projected to the screen. Geometry lives in GroupGeometry. */
	private Shape buildGroupShape(List<WorldPoint> cells, WorldView wv, int plane)
	{
		final WorldPoint ref = cells.get(0);
		final LocalPoint refLp = LocalPoint.fromWorld(wv, ref);
		if (refLp == null)
		{
			return null;
		}
		final int z = Perspective.getTileHeight(client, refLp, plane);
		final double inset = inset();

		List<int[]> tiles = new ArrayList<>();
		for (WorldPoint c : cells)
		{
			tiles.add(new int[]{c.getX(), c.getY()});
		}
		List<List<double[]>> loops = GroupGeometry.build(tiles, ref.getX(), ref.getY(), TILE,
			inset, TILE / 2.0 - inset, Math.max(inset, 8), config.singleTileShape().getExponent(), CORNER_STEPS);
		if (loops.isEmpty())
		{
			return null;
		}

		Path2D.Double path = new Path2D.Double(Path2D.WIND_EVEN_ODD); // even-odd -> holes stay empty
		for (List<double[]> loop : loops)
		{
			boolean first = true;
			for (double[] pt : loop)
			{
				int lx = refLp.getX() - TILE / 2 + (int) Math.round(pt[0]);
				int ly = refLp.getY() - TILE / 2 + (int) Math.round(pt[1]);
				Point p = Perspective.localToCanvas(client, lx, ly, z);
				if (p == null)
				{
					return null;
				}
				if (first)
				{
					path.moveTo(p.getX(), p.getY());
					first = false;
				}
				else
				{
					path.lineTo(p.getX(), p.getY());
				}
			}
			path.closePath();
		}
		return path;
	}

	// =====================================================================
	// Painting
	// =====================================================================

	private void paintRing(Graphics2D g, Ring r, int plane)
	{
		Shape s = buildRingShape(r, plane);
		if (s != null)
		{
			paint(g, s, r.color);
		}
	}

	private void paint(Graphics2D g, Shape shape, Color color)
	{
		final int alpha = color.getAlpha();
		final int fillAlpha = alpha * config.fillOpacity() / 100;
		final float w = config.borderWidth();

		if (fillAlpha > 0)
		{
			g.setColor(withAlpha(color, fillAlpha));
			g.fill(shape);
		}
		if (alpha == 0)
		{
			return;
		}
		if (config.softGlow())
		{
			g.setStroke(new BasicStroke(w * 4f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(withAlpha(color, alpha / 6));
			g.draw(shape);
			g.setStroke(new BasicStroke(w * 2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.setColor(withAlpha(color, alpha / 3));
			g.draw(shape);
		}
		g.setStroke(new BasicStroke(w, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		g.setColor(color);
		g.draw(shape);
	}

	/** Convex hulls of all visible NPCs and players. */
	private Area actorMask(WorldView wv)
	{
		Area mask = new Area();
		for (NPC n : wv.npcs())
		{
			addHull(mask, n);
		}
		for (Player p : wv.players())
		{
			addHull(mask, p);
		}
		return mask;
	}

	private static void addHull(Area mask, Actor a)
	{
		if (a == null)
		{
			return;
		}
		Shape hull = a.getConvexHull();
		if (hull != null)
		{
			mask.add(new Area(hull));
		}
	}

	private static Color withAlpha(Color c, int alpha)
	{
		return new Color(c.getRed(), c.getGreen(), c.getBlue(), Math.max(0, Math.min(255, alpha)));
	}

	private static Color opaque(Color c)
	{
		return withAlpha(c, 255);
	}
}
