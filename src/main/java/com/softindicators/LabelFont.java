package com.softindicators;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum LabelFont
{
	/** Clean, smooth system font (Segoe UI on Windows, or the custom font name). */
	MODERN("Modern"),
	/** The classic in-game pixel font. */
	RUNESCAPE("RuneScape");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
