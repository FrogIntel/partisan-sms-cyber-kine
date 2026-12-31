package com.moez.QKSMS.common.util

import com.moez.QKSMS.common.util.TopicRules.Topic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** All samples are invented; numbers are from Ofcom's drama range. */
class GamblingSpamRulesTest {

    private val unknown = "+44 7700 900322"

    private fun spam(sender: String, text: String) =
            assertEquals(text, Topic.SPAM, TopicRules.classify(sender, text))

    private fun notSpam(sender: String, text: String) =
            assertFalse(text, TopicRules.classify(sender, text) == Topic.SPAM)

    @Test fun gambling_spam_is_caught() {
        spam(unknown, "50 free casino spins inside")
        spam("LUCKYSPIN", "200 free spins on our new slots! Deposit today and claim your bonus")
        spam(unknown, "Bet now on tonight's match and get a 50 pound free bet. Sign up at bets.example.com")
        spam(unknown, "Jackpot now 2,000,000! Play the lottery online, deposit bonus for new players")
        spam("85511", "Poker tournament tonight: win big, claim your welcome bonus")
        spam(unknown, "Bingo bonanza! Deposit 10 get 30 bonus. T&Cs apply. Reply STOP to opt out")
        spam(unknown, "Odds boost on the big race this weekend. Join our bookmaker now")
        spam(unknown, "Roulette and blackjack tables open, 100% deposit bonus waiting")
        spam(unknown, "You have a wager bonus of 25 waiting, claim it before it expires")
    }

    @Test fun disguised_gambling_spellings_are_caught() {
        spam(unknown, "C A S I N O bonus: 100 free spins, claim now")
        spam(unknown, "cas1no free spins for you, deposit today")
        spam(unknown, "F.R.E.E spins at our sl0ts site, sign up")
        spam(unknown, "JACKP0T winner! Claim your lotto prize at lotto.example.com")
        spam(unknown, "B0NUS spins at our c\u0430sino, register today")
    }

    @Test fun ordinary_messages_about_games_or_bets_stay_out_of_spam() {
        notSpam("Sam (demo)", "want to bet?")
        notSpam("Sam (demo)", "poker night at mine on Friday")
        notSpam("Sam (demo)", "I bet you'll be late again lol")
        notSpam("Jo (demo)", "Bingo night at the village hall Sunday")
        notSpam("Sam (demo)", "Did you see the odds on the match?")
        notSpam("Sam (demo)", "We won the pub quiz last night, great fun")
        notSpam("Sam (demo)", "Spin the bottle at the party?")
        notSpam("Work (demo)", "Our lottery syndicate numbers are in, good luck")
        notSpam("Sam (demo)", "Casino night was fun, thanks for driving")
        notSpam("Sam (demo)", "Bet you can't eat just one")
    }

    @Test fun bonus_offers_from_brand_senders_are_caught() {
        // Texts from the 4104 phone test (24 Dec)
        spam("GarrisonBET", "One more night of over 1000 G.BP in BONUSES - Click to start: http...")
        spam("FreezeSpins", "Begin with 1000 G BP or more. Tonight and limited until Midnight. F...")
        // The same brands saved under another contact name: the address is still checked
        spam(TopicRules.senderLabel("Gary (demo)", listOf("GarrisonBET")), "Your weekend starts here, 500 G.BP waiting")
        spam(TopicRules.senderLabel("Fred (demo)", listOf("FreezeSpins")), "Tonight only: 1000 G BP or more in bonuses waiting for you")
        // Same wording from a plain number
        spam(unknown, "One more night of over 1000 GBP in bonuses - click to start")
        spam(unknown, "Begin with £1000 or more. Limited until midnight")
    }

    @Test fun names_containing_bet_or_spin_are_not_brands() {
        notSpam("Elizabeth", "Are we still on for dinner tonight?")
        notSpam("Beth", "Running 10 minutes late")
        notSpam("Betty (demo)", "Thanks for the birthday card!")
        notSpam("Sam (demo)", "I got a bonus at work, drinks on me")
        notSpam("Sam (demo)", "Begin with the first chapter and tell me what you think")
        notSpam("Shop (demo)", "Sale ends at midnight, up to 50% off")
    }

    @Test fun the_keyword_rule_switch_also_turns_gambling_scoring_off() {
        assertEquals(Topic.OTHER, TopicRules.classify(unknown,
                "Roulette and blackjack tables open, 100% deposit bonus waiting", setOf("links")))
    }
}
