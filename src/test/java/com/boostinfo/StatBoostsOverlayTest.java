package com.boostinfo;

import java.util.Collections;
import java.util.List;
import net.runelite.api.Client;
import net.runelite.api.Skill;
import net.runelite.client.game.SkillIconManager;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class StatBoostsOverlayTest
{
	@Test
	public void heldBoostUsesPotionExpiryForVisibilityAndColour()
	{
		Client client = mock(Client.class);
		when(client.getBoostedSkillLevel(Skill.ATTACK)).thenReturn(118);
		when(client.getRealSkillLevel(Skill.ATTACK)).thenReturn(99);
		StatDecayTracker decay = mock(StatDecayTracker.class);
		when(decay.ticksUntilExpired(19)).thenReturn(1800);
		TimerTracker timers = mock(TimerTracker.class);
		TimerTracker.ActiveTimer divine = new TimerTracker.ActiveTimer();
		when(timers.snapshot()).thenReturn(Collections.singletonMap(TimerType.DIVINE_COMBAT, divine));
		when(timers.secondsLeft(divine)).thenReturn(61.0, 10.0);
		BoostInfoConfig config = new BoostInfoConfig()
		{
			@Override
			public ShowMode showMode()
			{
				return ShowMode.WHEN_LOW;
			}
		};
		StatBoostsOverlay overlay = new StatBoostsOverlay(client, config, mock(SkillIconManager.class),
			decay, timers, mock(PotionReminder.class), null, null, null);
		assertTrue(overlay.statEntries().isEmpty());
		List<Entry> rows = overlay.statEntries();
		assertEquals(1, rows.size());
		assertEquals(Colors.LOW, rows.get(0).color);
	}
}
