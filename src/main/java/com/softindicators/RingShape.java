package com.softindicators;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * Shape of a single tile as a superellipse: |x|^n + |y|^n = 1.
 * n = 2 is a circle, n = 5 a soft rounded square.
 * Larger areas (2x2 NPCs, linked ground tiles) become rectangles whose
 * corners use exactly this single-tile rounding.
 */
@Getter
@RequiredArgsConstructor
public enum RingShape
{
	ROUND("Round", 2.0),
	SQUARE("Rounded square", 5.0);

	private final String label;
	private final double exponent;

	@Override
	public String toString()
	{
		return label;
	}
}
