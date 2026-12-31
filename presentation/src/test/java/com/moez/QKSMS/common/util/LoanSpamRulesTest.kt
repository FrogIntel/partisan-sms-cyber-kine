package com.moez.QKSMS.common.util

import com.moez.QKSMS.common.util.TopicRules.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.Assert.assertTrue

/** All samples are invented; numbers are from Ofcom's drama range. */
class LoanSpamRulesTest {

    private val unknown = "+44 7700 900321"

    private fun spam(sender: String, text: String) =
            assertEquals(text, Topic.SPAM, TopicRules.classify(sender, text))

    private fun notSpam(sender: String, text: String) =
            assertFalse(text, TopicRules.classify(sender, text) == Topic.SPAM)

    @Test fun loan_and_lend_spam_without_the_old_keywords_is_caught() {
        spam(unknown, "Need cash fast? Borrow up to 5000 with our flexible lending. Apply now at quicklend.example.com")
        spam("LENDFAST", "Hi, you are eligible for a loan of up to 3000. Bad credit accepted. Apply today")
        spam("85500", "Pre-approved! Get funds in your account within 24h. Reply YES to continue")
        spam(unknown, "Short-term loans from 100 to 2000. No credit check. Click to apply")
        spam(unknown, "Your lending application is approved. Accept your offer now")
        spam("CashNow", "Guarantor lending available, APR from 18.9%. Check your quote")
        spam(unknown, "We can lend you money today. Instant decision, funds sent same day")
        spam(unknown, "Credit broker: lenders for bad credit, CCJs ok. Apply online")
        spam(unknown, "Payday advance: borrow 200 today and repay on payday")
    }

    @Test fun disguised_spellings_are_caught() {
        spam(unknown, "Need a l o a n? We can help, apply now for up to 5000")
        spam(unknown, "L.O.A.N approved for you! Funds today, reply YES")
        spam(unknown, "Get a l0an of up to 2000, bad credit ok, apply here")
        spam(unknown, "Quick l3nding: c4sh in your account today, apply now")
        spam(unknown, "B0rr0w up to 1500. Instant decision. Click to apply")
        spam(unknown, "Need a lo\u0430n? Approved in minutes, funds today")
    }

    @Test fun the_existing_loan_keyword_still_works() {
        spam(unknown, "Your loan is approved. Act now!")
    }

    @Test fun ordinary_messages_about_lending_or_borrowing_stay_out_of_spam() {
        notSpam("Sam (demo)", "can I borrow your charger")
        notSpam("Sam (demo)", "Could you lend me a tenner for lunch? I'll pay you back")
        notSpam("Sam (demo)", "Thanks for lending me your ladder yesterday")
        notSpam("Mum (demo)", "Did you borrow my umbrella?")
        notSpam("Sam (demo)", "I'll lend you the book on Friday")
        notSpam("Jo (demo)", "Can you loan me your bike for the weekend?")
        notSpam("Bank (demo)", "Your credit card payment of 45.00 was received")
        notSpam("Sam (demo)", "Remember to bring cash for the taxi")
        notSpam("Sam (demo)", "Are you free to borrow a tent from the club?")
        notSpam("Sam (demo)", "The library lets you borrow up to 10 books")
        notSpam("Sam (demo)", "I owe you 5 quid from last night")
    }

    @Test fun the_keyword_rule_switch_also_turns_loan_scoring_off() {
        assertEquals(Topic.OTHER, TopicRules.classify(unknown,
                "Need cash fast? Borrow up to 5000 with our lending. Apply now", setOf("links")))
    }

    @Test fun loan_offers_that_never_say_loan_are_caught() {
        // Texts from the 4104 phone test (24 Dec), sender numbers invented
        spam(unknown, "Need £500 today? Apply with Pay Penguin. Fast payout p...")
        spam(unknown, "...have approved your £300. To review our terms visit h...")
        spam("PayPenguin", "Need 800 GBP now? Apply online for a fast payout")
        spam(unknown, "Good news, we have approved your 250 pounds. Review our terms")
        spam(unknown, "You are approved for £1,000. Instant payout")
        spam(unknown, "Fast payout straight to your bank. Apply today")
    }

    @Test fun ordinary_messages_about_money_stay_out_of_spam() {
        notSpam("Sam (demo)", "Need £20 for the taxi tonight?")
        notSpam("Mum (demo)", "Do you need £500 for the deposit? I can transfer it")
        notSpam("Bank (demo)", "Your payment of £300 was approved")
        notSpam("Work (demo)", "The manager approved your holiday request")
        notSpam("Jo (demo)", "Your refund of £30 has been approved and is on its way")
        notSpam("Sam (demo)", "I need £10, can you send it?")
    }

    @Test fun normalise_joins_split_letters_and_reads_leetspeak() {
        assertEquals("need a loan?", LoanSpamRules.normalise("Need a l o a n?"))
        assertEquals("loan approved", LoanSpamRules.normalise("L0AN approved"))
        assertTrue(LoanSpamRules.normalise("Borrow 5000").startsWith("borrow"))
    }
}
