package com.boostinfo;

import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.events.ChatMessage;
import net.runelite.client.config.ConfigManager;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class TimerTrackerTest
{
	@Test
	public void cannonsCanBreakAndBePickedUpIndependently()
	{
		Client client = mock(Client.class);
		ConfigManager profiles = mock(ConfigManager.class);
		TimerTracker timers = new TimerTracker(client, profiles);
		ChatMessage event = new ChatMessage();
		event.setType(ChatMessageType.GAMEMESSAGE);
		event.setMessage("You place the cannon base on the ground.");
		when(profiles.getRSProfileKey()).thenReturn("a");
		when(client.getWorld()).thenReturn(301);
		timers.onChatMessage(event);
		when(profiles.getRSProfileKey()).thenReturn("b");
		assertTrue(timers.snapshot().isEmpty());
		when(client.getWorld()).thenReturn(302);
		timers.onChatMessage(event);
		event.setMessage("Your cannon has broken!");
		timers.onChatMessage(event);
		assertEquals(1, timers.snapshot().size());
		assertEquals("W302", timers.snapshot().get(TimerType.CANNON_REPAIR).suffix);
		when(profiles.getRSProfileKey()).thenReturn("a");
		assertTrue(timers.snapshot().containsKey(TimerType.CANNON));
		assertEquals("W301", timers.snapshot().get(TimerType.CANNON).suffix);
		event.setMessage("You pick up the cannon. It's really heavy.");
		timers.onChatMessage(event);
		assertTrue(timers.snapshot().isEmpty());
		when(profiles.getRSProfileKey()).thenReturn("b");
		assertTrue(timers.snapshot().containsKey(TimerType.CANNON_REPAIR));
		timers.clear();
		assertTrue(timers.snapshot().isEmpty());
	}
}
