package com.moez.QKSMS.common.util

import com.moez.QKSMS.common.util.TopicRules.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SenderNameAndMissedCallTest {

    private fun label(title: String, vararg addresses: String) = TopicRules.senderLabel(title, addresses.toList())

    @Test fun `a lender brand sender id is spam even with ordinary text`() {
        assertEquals(Topic.SPAM, TopicRules.classify(label("CreditShark", "CreditShark"), "See you at six"))
        assertEquals(Topic.SPAM, TopicRules.classify(label("QuickLoans", "QuickLoans"), "Hi there"))
        assertEquals(Topic.SPAM, TopicRules.classify(label("Credit Shark", "Credit Shark"), "Hello"))
    }

    @Test fun `a saved contact name does not hide a brand sender id`() {
        assertEquals(Topic.SPAM, TopicRules.classify(label("Sam", "CreditShark"), "Lunch tomorrow?"))
    }

    @Test fun `gambling brand sender ids are spam even with ordinary text`() {
        assertTrue(SenderNameSpam.isSpamSenderLabel(label("GarrisonBET", "GarrisonBET")))
        assertTrue(SenderNameSpam.isSpamSenderLabel(label("FreezeSpins", "FreezeSpins")))
    }

    @Test fun `saved contacts with a phone number are not judged by their name`() {
        assertFalse(SenderNameSpam.isSpamSenderLabel(label("Cash Jones", "+44 7700 900123")))
        assertFalse(SenderNameSpam.isSpamSenderLabel(label("Credit Mills", "+447700900124")))
        assertEquals(Topic.OTHER, TopicRules.classify(label("Cash Jones", "+44 7700 900123"), "Are we still on for Sunday?"))
        assertFalse(SenderNameSpam.isSpamSenderId("+447700900123"))
        assertFalse(SenderNameSpam.isSpamSenderId("Elizabeth"))
        assertFalse(SenderNameSpam.isSpamSenderId("MONZO"))
    }

    @Test fun `not-spam marks still win over a brand sender id`() {
        assertEquals(Topic.OTHER, TopicRules.topicOf(7, label("CreditShark", "CreditShark"), "Hello", emptySet(), setOf(7), TopicRules.ALL_RULES))
    }

    @Test fun `missed call alerts are recognised`() {
        assertTrue(MissedCalls.isMissedCall("CALLALERT", "You missed a call from +44 7700 900321 at 18:42."))
        assertTrue(MissedCalls.isMissedCall("+447700900555", "Missed call from 07700 900555. Call 901 to hear your messages."))
        assertTrue(MissedCalls.isMissedCall("VOXI", "You've missed 2 calls from this number"))
        assertEquals(Topic.MISSED_CALL, TopicRules.classify("CALLALERT", "You missed a call from +44 7700 900321 at 18:42."))
    }

    @Test fun `personal messages about missed calls are not alerts`() {
        assertFalse(MissedCalls.isMissedCall("Sam", "Sorry I missed your call, ring me later"))
        assertFalse(MissedCalls.isMissedCall("Sam", "Call when you can. Need to talk."))
        assertEquals(Topic.OTHER, TopicRules.classify("Sam", "Sorry I missed your call, ring me later"))
    }
}
