package com.boostinfo;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.Item;
import net.runelite.api.ItemComposition;
import net.runelite.api.ItemContainer;
import net.runelite.api.MenuEntry;
import net.runelite.api.Skill;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.MenuOptionClicked;
import net.runelite.api.gameval.InventoryID;
import net.runelite.api.gameval.VarbitID;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.game.ItemManager;
import org.junit.Before;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import org.junit.Test;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class BoostChoiceTest
{
	private final Client client = mock(Client.class);
	private final ItemManager items = mock(ItemManager.class);
	private final ItemContainer inv = mock(ItemContainer.class);
	private final ConfigManager config = mock(ConfigManager.class);
	private final BoostChoice choice = new BoostChoice(client, items, config);
	private final Map<String, String> saved = new HashMap<>();
	private String profile = "accountA";
	private int nextId = 1;

	@Before
	public void setup()
	{
		when(client.getItemContainer(InventoryID.INV)).thenReturn(inv);
		when(config.getRSProfileKey()).thenAnswer(call -> profile);
		when(config.getRSProfileConfiguration(eq(BoostInfoConfig.GROUP), anyString()))
			.thenAnswer(call -> saved.get(profile + "/" + call.getArgument(1)));
		doAnswer(call ->
		{
			saved.put(profile + "/" + call.getArgument(1), call.getArgument(2));
			return null;
		}).when(config).setRSProfileConfiguration(eq(BoostInfoConfig.GROUP), anyString(), anyString());
	}

	private Item item(String name)
	{
		ItemComposition comp = mock(ItemComposition.class);
		when(comp.getName()).thenReturn(name);
		when(comp.getNote()).thenReturn(-1);
		when(items.getItemComposition(nextId)).thenReturn(comp);
		return new Item(nextId++, 1);
	}

	private void carry(Item... inventory)
	{
		when(inv.getItems()).thenReturn(inventory);
	}

	private void checkStyle(String regular, String divine, Skill... skills)
	{
		Item full = item(regular + "(4)");
		Item partial = item(regular + "(3)");
		Item alternative = item(divine + "(2)");
		carry(alternative, full);
		choice.clicked("Drink", full.getId());
		carry(alternative, partial);
		choice.confirm();
		for (Skill skill : skills)
		{
			assertEquals(partial, choice.select(skill, false));
		}
		carry(alternative);
		for (Skill skill : skills)
		{
			assertEquals(alternative, choice.select(skill, false));
		}
	}

	@Test
	public void meleeRemembersAllThreeStats()
	{
		checkStyle("Super combat potion", "Divine super combat potion", Skill.ATTACK, Skill.STRENGTH, Skill.DEFENCE);
	}

	@Test
	public void rangedPrefersRegularOverDivine()
	{
		checkStyle("Ranging potion", "Divine ranging potion", Skill.RANGED);
	}

	@Test
	public void magicPrefersRegularOverDivine()
	{
		checkStyle("Magic potion", "Divine magic potion", Skill.MAGIC);
	}

	@Test
	public void heartMustActivateAndBeReady()
	{
		Item heart = item("Imbued heart");
		Item magic = item("Divine magic potion(2)");
		carry(magic, heart);
		choice.clicked("Invigorate", heart.getId());
		choice.confirm();
		assertEquals(magic, choice.select(Skill.MAGIC, false));
		when(client.getVarbitValue(VarbitID.IMBUED_HEART_TIMER)).thenReturn(42);
		choice.confirm();
		assertEquals(magic, choice.select(Skill.MAGIC, true));
		assertEquals(heart, choice.select(Skill.MAGIC, false));
	}

	@Test
	public void lastDoseAndAnotherStyleDoNotLoseThePreference()
	{
		Item range = item("Ranging potion(1)");
		Item spare = item("Ranging potion(4)");
		Item divine = item("Divine ranging potion(1)");
		Item magic = item("Magic potion(1)");
		carry(range, spare, divine, magic);
		choice.clicked("Drink", range.getId());
		carry(divine, spare, magic);
		choice.confirm();
		choice.clicked("Drink", magic.getId());
		carry(divine, spare);
		choice.confirm();
		assertEquals(spare, choice.select(Skill.RANGED, false));
		choice.clicked("Drink", divine.getId());
		when(client.getTickCount()).thenReturn(6);
		choice.confirm();
		assertEquals(spare, choice.select(Skill.RANGED, false));
		choice.reset();
		assertEquals(spare, choice.select(Skill.RANGED, false));
	}

	@Test
	public void realMenuEventUpdatesReminderAndSkipsUnavailableItems()
	{
		BoostInfoConfig config = mock(BoostInfoConfig.class);
		when(config.reminderEnabled()).thenReturn(true);
		when(config.reminderRanged()).thenReturn(13);
		when(client.getVarbitValue(VarbitID.COMBAT_WEAPON_CATEGORY)).thenReturn(22);
		PotionReminder reminder = new PotionReminder(client, config, items, null, mock(TimerTracker.class), choice);
		Item full = item("Ranging potion(4)");
		Item partial = item("Ranging potion(3)");
		Item divine = item("Divine ranging potion(2)");
		carry(divine, full);
		MenuEntry menu = mock(MenuEntry.class);
		when(menu.getOption()).thenReturn("Drink");
		when(menu.getItemId()).thenReturn(full.getId());
		reminder.onMenuOptionClicked(new MenuOptionClicked(menu));
		carry(divine, partial);
		when(client.getBoostedSkillLevel(Skill.RANGED)).thenReturn(13);
		reminder.onGameTick(null);
		when(client.getBoostedSkillLevel(Skill.RANGED)).thenReturn(12);
		reminder.onGameTick(null);
		assertEquals("Use Ranging potion", reminder.needs().get(0).label());
		when(items.getItemComposition(partial.getId()).getNote()).thenReturn(1);
		reminder.onGameTick(null);
		assertEquals("Use Divine ranging potion", reminder.needs().get(0).label());
		carry(partial, item("Magic potion(4)"));
		reminder.onGameTick(null);
		assertTrue(reminder.needs().isEmpty());
		assertNull(choice.select(Skill.RANGED, false));
	}
	@Test
	public void timedExpiryFallsBackToSuitableReplacementAndStopsAfterUse()
	{
		Item range = item("Ranging potion(2)");
		Item combat = item("Super combat potion(3)");
		Item magic = item("Magic potion(2)");
		carry(range, combat, magic);
		assertEquals(range, choice.replacement(TimerType.DIVINE_RANGING, 1, Set.of()));
		assertEquals(combat, choice.replacement(TimerType.DIVINE_COMBAT, 1, Set.of()));
		assertEquals(magic, choice.replacement(TimerType.DIVINE_MAGIC, 1, Set.of()));
		assertNull(choice.replacement(TimerType.DIVINE_COMBAT, 1, Set.of(TimerType.OVERLOAD)));
		choice.clicked("Drink", range.getId());
		carry(item("Ranging potion(1)"), combat, magic);
		choice.confirm();
		assertNull(choice.replacement(TimerType.DIVINE_RANGING, 1, Set.of()));
	}
	private void drink(String name)
	{
		Item full = item(name + "(4)");
		carry(full);
		choice.clicked("Drink", full.getId());
		carry(item(name + "(3)"));
		choice.confirm();
	}

	@Test
	public void allThreeStylesSurviveWorldHopLogoutAndRestart()
	{
		drink("Super combat potion");
		drink("Ranging potion");
		drink("Magic potion");
		Item melee = item("Super combat potion(1)");
		Item range = item("Ranging potion(2)");
		Item magic = item("Magic potion(4)");
		carry(item("Divine super combat potion(1)"), item("Divine ranging potion(1)"),
			item("Divine magic potion(1)"), melee, range, magic);
		PotionReminder reminder = new PotionReminder(client, null, items, null, null, choice);
		for (GameState state : new GameState[]{GameState.HOPPING, GameState.LOGIN_SCREEN})
		{
			GameStateChanged event = new GameStateChanged();
			event.setGameState(state);
			reminder.onGameStateChanged(event);
			assertEquals(melee, choice.select(Skill.ATTACK, false));
			assertEquals(melee, choice.select(Skill.STRENGTH, false));
			assertEquals(melee, choice.select(Skill.DEFENCE, false));
			assertEquals(range, choice.select(Skill.RANGED, false));
			assertEquals(magic, choice.select(Skill.MAGIC, false));
		}
		BoostChoice restarted = new BoostChoice(client, items, config);
		assertEquals(melee, restarted.select(Skill.ATTACK, false));
		assertEquals(range, restarted.select(Skill.RANGED, false));
		assertEquals(magic, restarted.select(Skill.MAGIC, false));
	}

	@Test
	public void accountChangesIsolatePreferencesAndDiscardPendingClicks()
	{
		drink("Ranging potion");
		Item regular = item("Ranging potion(1)");
		Item divine = item("Divine ranging potion(1)");
		carry(regular, divine);
		choice.clicked("Drink", regular.getId());
		profile = "accountB";
		carry(divine);
		choice.confirm();
		carry(regular, divine);
		assertEquals(divine, choice.select(Skill.RANGED, false));
		drink("Divine ranging potion");
		carry(regular, divine);
		profile = "accountA";
		assertEquals(regular, choice.select(Skill.RANGED, false));
		profile = "accountB";
		assertEquals(divine, choice.select(Skill.RANGED, false));
	}

	@Test
	public void fallbackDoesNotOverwritePreferenceUntilConsumed()
	{
		drink("Ranging potion");
		Item regular = item("Ranging potion(1)");
		Item divine = item("Divine ranging potion(1)");
		carry(divine);
		assertEquals(divine, choice.select(Skill.RANGED, false));
		choice.reset();
		carry(regular, divine);
		assertEquals(regular, choice.select(Skill.RANGED, false));
		drink("Divine ranging potion");
		choice.reset();
		carry(item("Divine bastion potion(4)"), regular, divine);
		assertEquals(divine, choice.select(Skill.RANGED, false));
	}

	@Test
	public void heartPreferencePersistsButCooldownIsCheckedLive()
	{
		Item heart = item("Saturated heart");
		Item magic = item("Divine magic potion(2)");
		carry(magic, heart);
		choice.clicked("Invigorate", heart.getId());
		when(client.getVarbitValue(VarbitID.IMBUED_HEART_TIMER)).thenReturn(42);
		choice.confirm();
		choice.reset();
		assertEquals(magic, choice.select(Skill.MAGIC, true));
		assertEquals(heart, choice.select(Skill.MAGIC, false));
	}
}
