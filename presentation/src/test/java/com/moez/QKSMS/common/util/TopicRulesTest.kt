package com.moez.QKSMS.common.util

import com.moez.QKSMS.common.util.TopicRules.Topic
import org.junit.Assert.assertEquals
import org.junit.Test

class TopicRulesTest {

    private val unknown = "+44 7700 900142"

    private fun check(expected: Topic, sender: String, text: String) =
            assertEquals(text, expected, TopicRules.classify(sender, text))

    @Test fun `spam wording is caught from any sender`() {
        check(Topic.SPAM, unknown, "WINNER you have won a prize, claim now")
        check(Topic.SPAM, "LUCKYSPIN", "50 free casino spins inside")
        check(Topic.SPAM, unknown, "Your account is suspended. Verify your account")
    }

    @Test fun `a link counts as spam only from a bare number`() {
        check(Topic.SPAM, unknown, "Pay at https://fee.example.net/pay")
        check(Topic.OTHER, "Sam (demo)", "Look at https://example.com/cat")
    }

    @Test fun `everyday topics are sorted`() {
        check(Topic.DELIVERY, "COURIER", "Your parcel is out for delivery today")
        check(Topic.PINCODE, "VAULT9", "Your verification code is 482913")
        check(Topic.ADVERT, "SHOP", "Exclusive 20% off this weekend")
        check(Topic.OTHER, "Sam (demo)", "See you at the usual place")
    }

    @Test fun `the app's own link tracker test is not spam`() {
        check(Topic.OTHER, unknown, UrlCleaner.TEST_MESSAGE)
        check(Topic.SPAM, unknown, UrlCleaner.TEST_MESSAGE + " https://example.com/x")
    }

    @Test fun `a code with a link stays a pincode`() {
        check(Topic.PINCODE, unknown, "Your code is 482913 https://example.com")
    }

    @Test fun `words are matched from their start`() {
        check(Topic.OTHER, "Sam (demo)", "That sounds ideal, the wholesaler reloaned it")
    }

    @Test fun `each rule can be switched off`() {
        assertEquals(Topic.OTHER, TopicRules.classify(unknown, "casino night", setOf("links")))
        assertEquals(Topic.OTHER, TopicRules.classify(unknown, "see https://example.com", setOf("keywords")))
    }

    @Test fun `the user's marks beat the rules`() {
        val rules = TopicRules.ALL_RULES
        assertEquals(Topic.OTHER, TopicRules.topicOf(7, unknown, "casino", emptySet(), setOf(7L), rules))
        assertEquals(Topic.DELIVERY, TopicRules.topicOf(7, "FOX", "Congrats, parcel shipped", emptySet(), setOf(7L), rules))
        assertEquals(Topic.SPAM, TopicRules.topicOf(8, "Sam", "hello", setOf(8L), emptySet(), rules))
    }
}
