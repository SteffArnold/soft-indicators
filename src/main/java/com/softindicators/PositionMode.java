package com.softindicators;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PositionMode
{
	/** Follows the visible model, glides while moving. */
	SMOOTH("Smooth"),
	/** The tile the server sees the NPC on. */
	TRUE_TILE("True tile");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
