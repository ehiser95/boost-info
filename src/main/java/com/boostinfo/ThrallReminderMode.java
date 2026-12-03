package com.boostinfo;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ThrallReminderMode
{
	AFTER_EXPIRY("After your thrall runs out"),
	ALWAYS("Always");

	private final String label;

	@Override
	public String toString()
	{
		return label;
	}
}
