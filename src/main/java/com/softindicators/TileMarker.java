package com.softindicators;

import java.awt.Color;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Stored ground marker. Field names match RuneLite's "Ground Markers" plugin,
 * so its data and exports can be imported directly (it simply has no "group").
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
class TileMarker
{
	private int regionId;
	private int regionX;
	private int regionY;
	private int z;
	/** null = default color from the config. */
	private Color color;
	private String label;
	/** Tiles with the same group id are drawn as one connected shape. null = single tile. */
	private Integer group;

	boolean sameTile(TileMarker o)
	{
		return regionId == o.regionId && regionX == o.regionX && regionY == o.regionY && z == o.z;
	}
}
