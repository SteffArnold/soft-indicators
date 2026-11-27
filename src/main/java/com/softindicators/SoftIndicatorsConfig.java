package com.softindicators;

import java.awt.Color;
import net.runelite.client.config.Alpha;
import net.runelite.client.config.Config;
import net.runelite.client.config.ConfigGroup;
import net.runelite.client.config.ConfigItem;
import net.runelite.client.config.ConfigSection;
import net.runelite.client.config.Range;
import net.runelite.client.config.Units;

/**
 * Colors carry an alpha channel: alpha = border opacity.
 * The fill uses "Fill opacity" percent of that.
 */
@ConfigGroup(SoftIndicatorsConfig.GROUP)
public interface SoftIndicatorsConfig extends Config
{
	String GROUP = "softindicators";

	@ConfigSection(name = "Style", description = "Shape and look of all markings", position = 0)
	String styleSection = "style";

	@ConfigSection(name = "Player", description = "Your own tile and true tile", position = 1)
	String playerSection = "player";

	@ConfigSection(name = "Friends & Groups", description = "Tiles under other players", position = 2)
	String socialSection = "social";

	@ConfigSection(name = "Mouse Hover", description = "Tile under the mouse", position = 3)
	String hoverSection = "hover";

	@ConfigSection(name = "Ground Markers", description = "Shift + right-click a tile to mark, label, color or link it", position = 4)
	String markerSection = "markers";

	@ConfigSection(name = "NPCs", description = "Highlighted NPCs and bosses", position = 5)
	String npcSection = "npcs";

	@ConfigSection(name = "Import / Export", description = "Tick a box to run the action", position = 6, closedByDefault = true)
	String toolsSection = "tools";

	// ============================== Style ==============================

	@ConfigItem(keyName = "singleTileShape", name = "Single tile shape",
		description = "Shape of every 1x1 marking. Larger NPCs and linked tiles become rectangles with the same corner rounding",
		section = styleSection, position = 0)
	default RingShape singleTileShape()
	{
		return RingShape.SQUARE;
	}

	@Range(min = 40, max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "size", name = "Size",
		description = "Size inside a tile. Below 100% leaves a small gap to neighbouring tiles",
		section = styleSection, position = 1)
	default int size()
	{
		return 85;
	}

	@Range(min = 1, max = 5)
	@ConfigItem(keyName = "borderWidth", name = "Border width",
		description = "", section = styleSection, position = 2)
	default int borderWidth()
	{
		return 2;
	}

	@Range(max = 100)
	@Units(Units.PERCENT)
	@ConfigItem(keyName = "fillOpacity", name = "Fill opacity",
		description = "Fill relative to the color's opacity (0 = no fill)", section = styleSection, position = 3)
	default int fillOpacity()
	{
		return 15;
	}

	@ConfigItem(keyName = "softGlow", name = "Soft glow",
		description = "Soft glowing edge instead of a hard line", section = styleSection, position = 4)
	default boolean softGlow()
	{
		return true;
	}

	@ConfigItem(keyName = "coverMarkings", name = "Characters cover markings",
		description = "NPCs and players are drawn in front of tiles and rings", section = styleSection, position = 5)
	default boolean coverMarkings()
	{
		return true;
	}

	@ConfigItem(keyName = "coverLabels", name = "Characters cover labels",
		description = "NPCs and players hide ground marker labels behind them", section = styleSection, position = 6)
	default boolean coverLabels()
	{
		return true;
	}

	@ConfigItem(keyName = "labelFont", name = "Text font",
		description = "Font for labels and names. Modern = smooth system font", section = styleSection, position = 7)
	default LabelFont labelFont()
	{
		return LabelFont.MODERN;
	}

	@ConfigItem(keyName = "customFont", name = "Custom font name",
		description = "Any font installed on your PC (e.g. Segoe UI, Arial, Verdana). Empty = Segoe UI. Only used with Modern",
		section = styleSection, position = 8)
	default String customFont()
	{
		return "";
	}

	@Range(min = 8, max = 24)
	@ConfigItem(keyName = "labelFontSize", name = "Text size",
		description = "Only used with Modern", section = styleSection, position = 9)
	default int labelFontSize()
	{
		return 13;
	}

	@ConfigItem(keyName = "labelBold", name = "Bold text",
		description = "Only used with Modern", section = styleSection, position = 10)
	default boolean labelBold()
	{
		return true;
	}

	// ============================== Player ==============================

	@ConfigItem(keyName = "ownTile", name = "Own tile", description = "Marking under your character",
		section = playerSection, position = 0)
	default boolean ownTile()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "ownTileColor", name = "Own tile color", description = "", section = playerSection, position = 1)
	default Color ownTileColor()
	{
		return new Color(0x00, 0x38, 0xD5, 200);
	}

	@ConfigItem(keyName = "ownName", name = "Show own name", description = "Your display name above your character",
		section = playerSection, position = 2)
	default boolean ownName()
	{
		return false;
	}

	@ConfigItem(keyName = "trueTile", name = "True tile", description = "The tile the server sees you on",
		section = playerSection, position = 3)
	default boolean trueTile()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "trueTileColor", name = "True tile color", description = "", section = playerSection, position = 4)
	default Color trueTileColor()
	{
		return new Color(0x20, 0x29, 0x5F, 220);
	}

	@ConfigItem(keyName = "destinationTile", name = "Destination tile", description = "The tile you are walking to",
		section = playerSection, position = 5)
	default boolean destinationTile()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "destinationTileColor", name = "Destination tile color", description = "",
		section = playerSection, position = 6)
	default Color destinationTileColor()
	{
		return new Color(0x80, 0x80, 0x80, 200);
	}

	// ============================== Friends & Groups ==============================

	@ConfigItem(keyName = "groupTiles", name = "Group",
		description = "RuneLite party, Group Ironman group and (optionally) everyone in raids/instances",
		section = socialSection, position = 0)
	default boolean groupTiles()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "groupColor", name = "Group color", description = "", section = socialSection, position = 1)
	default Color groupColor()
	{
		return new Color(0x66, 0xEA, 0x5B, 200);
	}

	@ConfigItem(keyName = "groupInInstances", name = "Everyone in instances is group",
		description = "In raids and other instances, every other player counts as group", section = socialSection, position = 2)
	default boolean groupInInstances()
	{
		return true;
	}

	@ConfigItem(keyName = "friendTiles", name = "Friends", description = "Players on your friends list",
		section = socialSection, position = 3)
	default boolean friendTiles()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "friendColor", name = "Friends color", description = "", section = socialSection, position = 4)
	default Color friendColor()
	{
		return new Color(0x00, 0xFF, 0x26, 200);
	}

	@ConfigItem(keyName = "clanTiles", name = "Clan chat", description = "Clan and friends chat members",
		section = socialSection, position = 5)
	default boolean clanTiles()
	{
		return false;
	}

	@Alpha
	@ConfigItem(keyName = "clanColor", name = "Clan chat color", description = "", section = socialSection, position = 6)
	default Color clanColor()
	{
		return new Color(0xAA, 0x00, 0xFF, 200);
	}

	@ConfigItem(keyName = "playerNames", name = "Show names",
		description = "Display names above highlighted players (group, friends, clan) in their color",
		section = socialSection, position = 7)
	default boolean playerNames()
	{
		return true;
	}

	@ConfigItem(keyName = "colorizeMenu", name = "Colorize player menu",
		description = "Player names in the right-click menu use their color", section = socialSection, position = 8)
	default boolean colorizeMenu()
	{
		return true;
	}

	// ============================== Mouse Hover ==============================

	@ConfigItem(keyName = "hoverTile", name = "Hover tile", description = "", section = hoverSection, position = 0)
	default boolean hoverTile()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "hoverTileColor", name = "Hover tile color", description = "", section = hoverSection, position = 1)
	default Color hoverTileColor()
	{
		return new Color(255, 255, 255, 70);
	}

	// ============================== Ground Markers ==============================

	@ConfigItem(keyName = "groundMarkers", name = "Ground markers", description = "", section = markerSection, position = 0)
	default boolean groundMarkers()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "groundMarkerColor", name = "Default color",
		description = "Color for markers without their own color", section = markerSection, position = 1)
	default Color groundMarkerColor()
	{
		return new Color(0xFF, 0xFF, 0x00, 200);
	}

	@ConfigItem(keyName = "groundLabels", name = "Show labels", description = "", section = markerSection, position = 2)
	default boolean groundLabels()
	{
		return true;
	}

	@ConfigItem(keyName = "groundMenu", name = "Shift-click menu",
		description = "Shift + right-click: Mark, Label, Color, Link, Unlink, Unmark", section = markerSection, position = 3)
	default boolean groundMenu()
	{
		return true;
	}

	// ============================== NPCs ==============================

	@ConfigItem(keyName = "npcTiles", name = "NPC tiles", description = "", section = npcSection, position = 0)
	default boolean npcTiles()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "npcColor", name = "NPC color", description = "", section = npcSection, position = 1)
	default Color npcColor()
	{
		return new Color(141, 72, 72, 220);
	}

	@ConfigItem(keyName = "npcList", name = "NPCs to highlight",
		description = "Comma separated, * as wildcard (e.g. Goblin*). Shift + right-click an NPC to tag/untag it",
		section = npcSection, position = 2)
	default String npcList()
	{
		return "";
	}

	@ConfigItem(keyName = "npcTrueTile", name = "NPC true tile",
		description = "Additionally show the tile(s) the server sees the NPC on. Large NPCs get their full size",
		section = npcSection, position = 3)
	default boolean npcTrueTile()
	{
		return true;
	}

	@Alpha
	@ConfigItem(keyName = "npcTrueTileColor", name = "NPC true tile color", description = "",
		section = npcSection, position = 4)
	default Color npcTrueTileColor()
	{
		return new Color(220, 120, 120, 150);
	}

	@ConfigItem(keyName = "npcNames", name = "Draw names above NPC", description = "", section = npcSection, position = 5)
	default boolean npcNames()
	{
		return false;
	}

	@ConfigItem(keyName = "ignoreDeadNpcs", name = "Ignore dead NPCs", description = "", section = npcSection, position = 6)
	default boolean ignoreDeadNpcs()
	{
		return true;
	}

	@ConfigItem(keyName = "ignorePets", name = "Ignore pets", description = "", section = npcSection, position = 7)
	default boolean ignorePets()
	{
		return true;
	}

	@ConfigItem(keyName = "npcTagMenu", name = "Shift-click tag menu",
		description = "Shift + right-click an NPC: Tag / Untag", section = npcSection, position = 8)
	default boolean npcTagMenu()
	{
		return true;
	}

	// ============================== Import / Export ==============================

	@ConfigItem(keyName = "actionImportGroundMarkers", name = "Import from Ground Markers",
		description = "Copies all markers from RuneLite's Ground Markers plugin (duplicates are skipped)",
		section = toolsSection, position = 0)
	default boolean actionImportGroundMarkers()
	{
		return false;
	}

	@ConfigItem(keyName = "actionExport", name = "Export area to clipboard",
		description = "Copies all markers of the loaded area to the clipboard", section = toolsSection, position = 1)
	default boolean actionExport()
	{
		return false;
	}

	@ConfigItem(keyName = "actionImport", name = "Import from clipboard",
		description = "Imports markers from the clipboard (Ground Markers exports work too)", section = toolsSection, position = 2)
	default boolean actionImport()
	{
		return false;
	}

	@ConfigItem(keyName = "actionClear", name = "Clear area (!)",
		description = "Deletes ALL markers in the loaded area. Export first if you want to keep them", section = toolsSection, position = 3)
	default boolean actionClear()
	{
		return false;
	}
}
