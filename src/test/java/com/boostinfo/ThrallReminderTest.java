package com.boostinfo;

import net.runelite.api.Client;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuEntry;
import net.runelite.api.Skill;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ThrallReminderTest
{
	@Test
	public void onlyConfirmedThrallsCanExpire()
	{
		Client client = mock(Client.class);
		CombatTracker combat = mock(CombatTracker.class);
		ItemContainer inv = mock(ItemContainer.class);
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inv);
		when(inv.contains(ItemID.BOOK_OF_THE_DEAD)).thenReturn(true);
		when(client.getVarbitValue(VarbitID.SPELLBOOK)).thenReturn(3);
		when(client.getBoostedSkillLevel(Skill.MAGIC)).thenReturn(99);
		when(combat.attacking()).thenReturn(true);
		ThrallReminder tracker = new ThrallReminder(client, new BoostInfoConfig()
		{
			@Override
			public int thrallReminderDelay()
			{
				return 0;
			}
		}, combat);
		MenuEntry spell = mock(MenuEntry.class);
		when(spell.getParam1()).thenReturn(InterfaceID.MagicSpellbook.RESURRECT_GREATER_GHOST);
		tracker.onMenuOptionClicked(new MenuOptionClicked(spell));
		tracker.onGameTick(null);
		when(client.getTickCount()).thenReturn(11);
		tracker.onGameTick(null);
		assertFalse(tracker.show());

		when(client.getVarbitValue(VarbitID.ARCEUUS_RESURRECTION_ACTIVE)).thenReturn(1, 0);
		tracker.onGameTick(null);
		assertFalse(tracker.show());
		tracker.onGameTick(null);
		assertTrue(tracker.show());
	}
}
