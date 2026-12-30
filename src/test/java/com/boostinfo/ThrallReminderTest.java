package com.boostinfo;

import net.runelite.api.gameval.AnimationID;
import net.runelite.api.gameval.NpcID;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Test;

public class ThrallReminderTest
{
	// The settings' defaults
	private final ThrallReminder reminder = new ThrallReminder(null, new BoostInfoConfig()
	{
	}, null);

	private void quadrantFalls()
	{
		reminder.npcAnimation(NpcID.TFA_OCELLUS_P3, AnimationID.NPC_OCELLUS_QUADRANT_DESTROY_IN);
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
		reminder.npcAnimation(NpcID.TFA_OCELLUS_P2, AnimationID.NPC_OCELLUS_QUADRANT_DESTROY_IN);
		reminder.npcAnimation(NpcID.TFA_OCELLUS_P3, -1);
		assertFalse(reminder.quadrantFell());
		quadrantFalls();
		reminder.message("Your greater ghost thrall returns to the grave.");
		assertTrue(reminder.quadrantFell());
	}
}
