package com.boostinfo;

import net.runelite.api.ChatMessageType;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuEntry;
import net.runelite.api.NPC;
import net.runelite.api.Skill;
import net.runelite.api.events.AnimationChanged;
import net.runelite.api.events.ChatMessage;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.events.NpcDespawned;
import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.ItemID;
import net.runelite.api.gameval.NpcID;
import net.runelite.api.gameval.VarbitID;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ThrallReminderTest
{
	// The settings' defaults
	private final ThrallReminder reminder = new ThrallReminder(null, new BoostInfoConfig()
	{
	}, null);

	private final NPC boss = mock(NPC.class);

	private void animate(int id, int animation)
	{
		when(boss.getId()).thenReturn(id);
		when(boss.getAnimation()).thenReturn(animation);
		AnimationChanged event = new AnimationChanged();
		event.setActor(boss);
		reminder.onAnimationChanged(event);
	}

	private void quadrantFalls()
	{
		animate(NpcID.TFA_OCELLUS_P3, AnimationID.NPC_OCELLUS_QUADRANT_DESTROY_IN);
	}

	@Test
	public void eachQuadrantRemindsUntilYouResummon()
	{
		quadrantFalls();
		assertTrue(reminder.quadrantFell());
		reminder.message("You resurrect a greater ghost thrall.");
		assertFalse(reminder.quadrantFell());
		quadrantFalls();
		assertTrue(reminder.quadrantFell());
	}

	@Test
	public void finishingTheRoomStopsTheReminder()
	{
		quadrantFalls();
		reminder.message("Challenge complete: Ocellus.");
		assertFalse(reminder.quadrantFell());
	}

	@Test
	public void otherMessagesAndAnimationsAreIgnored()
	{
		animate(NpcID.TFA_OCELLUS_P2, AnimationID.NPC_OCELLUS_QUADRANT_DESTROY_IN);
		animate(NpcID.TFA_OCELLUS_P3, -1);
		assertFalse(reminder.quadrantFell());
		quadrantFalls();
		reminder.message("Your greater ghost thrall returns to the grave.");
		assertTrue(reminder.quadrantFell());
	}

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

	@Test
	public void leavingEncounterClearsQuadrant()
	{
		quadrantFalls();
		reminder.onNpcDespawned(new NpcDespawned(mock(NPC.class)));
		assertTrue(reminder.quadrantFell());
		reminder.onNpcDespawned(new NpcDespawned(boss));
		assertFalse(reminder.quadrantFell());
		quadrantFalls();
		GameStateChanged loading = new GameStateChanged();
		loading.setGameState(GameState.LOADING);
		reminder.onGameStateChanged(loading);
		assertFalse(reminder.quadrantFell());
	}

	@Test
	public void playerChatCannotDismissQuadrant()
	{
		quadrantFalls();
		ChatMessage event = new ChatMessage();
		event.setType(ChatMessageType.PUBLICCHAT);
		event.setMessage("Challenge complete: Ocellus.");
		reminder.onChatMessage(event);
		assertTrue(reminder.quadrantFell());
		event.setType(ChatMessageType.GAMEMESSAGE);
		reminder.onChatMessage(event);
		assertFalse(reminder.quadrantFell());
	}
}
