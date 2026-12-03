package com.boostinfo;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum SkillIconStyle
{
	GAME("Game icons"),
	HD_CLASSIC("HD classic"),
	HD_FLAT("HD flat colour");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
