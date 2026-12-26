package com.boostinfo;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class TimedBoostReminderTest
{
	private static final Set<TimerType> NONE = EnumSet.noneOf(TimerType.class);

	// The settings' defaults
	private final TimedBoostReminder reminder = new TimedBoostReminder(null, new BoostInfoConfig()
	{
	}, null, null, null);

	private final Map<TimerType, TimerTracker.ActiveTimer> active = new EnumMap<>(TimerType.class);

	private void on(TimerType type, int endTick)
	{
		TimerTracker.ActiveTimer t = new TimerTracker.ActiveTimer();
		t.endTick = endTick;
		active.put(type, t);
	}

	private void track(int tick)
	{
		reminder.track(active, tick, tick * 600L);
	}

	@Test
	public void divineFlashesThenRemindsUntilTheTimeIsUp()
	{
		on(TimerType.DIVINE_RANGING, 500);
		track(400);
		assertEquals(NONE, reminder.ending(active, 400));
		track(499);
		assertEquals(EnumSet.of(TimerType.DIVINE_RANGING), reminder.ending(active, 499));
		assertEquals(NONE, reminder.ended(499 * 600L));

		active.clear();
		track(500);
		assertEquals(EnumSet.of(TimerType.DIVINE_RANGING), reminder.ended(500 * 600L));
		assertEquals(NONE, reminder.ended(500 * 600L + 15_000));
	}

	@Test
	public void usingItAgainStopsTheReminder()
	{
		on(TimerType.DIVINE_RANGING, 500);
		track(499);
		active.clear();
		track(500);
		on(TimerType.DIVINE_RANGING, 1001);
		track(501);
		assertEquals(NONE, reminder.ended(501 * 600L));
		assertEquals(NONE, reminder.ending(active, 501));
	}

	@Test
	public void boostCutShortDoesNotRemind()
	{
		on(TimerType.OVERLOAD_RAID, 500);
		track(200);
		active.clear();
		track(201);
		assertEquals(NONE, reminder.ended(201 * 600L));
	}

	@Test
	public void combinedDivineRemindsOnce()
	{
		on(TimerType.DIVINE_BASTION, 500);
		on(TimerType.DIVINE_RANGING, 500);
		on(TimerType.DIVINE_DEFENCE, 500);
		track(499);
		assertEquals(EnumSet.of(TimerType.DIVINE_BASTION), reminder.ending(active, 499));
		// The single-stat timers can outlast the combined one by a tick
		active.remove(TimerType.DIVINE_BASTION);
		track(500);
		assertEquals(NONE, reminder.ending(active, 500));
		active.clear();
		track(501);
		assertEquals(EnumSet.of(TimerType.DIVINE_BASTION), reminder.ended(501 * 600L));
	}

	@Test
	public void heartOnlyRemindsOnceReady()
	{
		on(TimerType.IMBUED_HEART, 500);
		track(499);
		assertEquals(NONE, reminder.ending(active, 499));
		active.clear();
		track(500);
		assertEquals(EnumSet.of(TimerType.IMBUED_HEART), reminder.ended(500 * 600L));
	}

	@Test
	public void matchesTheRightItems()
	{
		assertTrue(TimedBoostReminder.gives(TimerType.DIVINE_COMBAT, "divine super combat potion(4)"));
		assertTrue(TimedBoostReminder.gives(TimerType.IMBUED_HEART, "saturated heart"));
		assertTrue(TimedBoostReminder.gives(TimerType.OVERLOAD_RAID, "overload (+)(4)"));
		assertFalse(TimedBoostReminder.gives(TimerType.DIVINE_RANGING, "ranging potion(4)"));
		assertFalse(TimedBoostReminder.gives(TimerType.IMBUED_HEART, "smouldering heart"));
	}
}
