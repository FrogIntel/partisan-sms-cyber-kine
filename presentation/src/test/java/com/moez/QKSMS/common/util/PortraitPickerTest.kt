package com.moez.QKSMS.common.util

import com.moez.QKSMS.common.util.PortraitPicker.Kind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PortraitPickerTest {

    /** Invented names and numbers from the range reserved for fiction. */
    private fun ordinarySenders(): List<Pair<String?, String>> {
        val names = listOf("Alex", "Sam", "Jordan", "Taylor", "Chris", "Jamie", "Morgan", "Riley", "Casey", "Robin",
                "Pat", "Lee", "Kim", "Jo", "Charlie", "Frankie", "Ash", "Drew", "Em", "Max", "Nico", "Luca", "Mia",
                "Zoe", "Ben", "Dan", "Tom", "Kate", "Anna", "Lucy", "Mum", "Dad", "Boss", "Pink", "Elizabeth")
        val out = mutableListOf<Pair<String?, String>>()
        for (n in names) for (s in listOf("", " Smith", " Jones", " Brown", " K", " M")) out += (n + s) to "+447700900000"
        for (i in 0 until 600) out += null to "+4477009%05d".format(i * 37 % 100000)
        return out
    }

    @Test fun `ordinary contacts use every people portrait about equally`() {
        val people = PortraitPicker.portraitsFor(Kind.PEOPLE)
        val counts = people.associateWith { 0 }.toMutableMap()
        var ordinary = 0
        for ((name, address) in ordinarySenders()) {
            if (PortraitPicker.kindOf(name, address) != Kind.PEOPLE) continue
            ordinary++
            val p = PortraitPicker.portraitFor(name, address)
            assertTrue("portrait $p not a people portrait", p in people)
            counts[p] = counts.getValue(p) + 1
        }
        val expected = ordinary.toDouble() / people.size
        counts.forEach { (p, c) ->
            assertTrue("portrait $p used $c times, expected about $expected", c > expected * 0.6 && c < expected * 1.4)
        }
    }

    @Test fun `every portrait in the app belongs to exactly one kind`() {
        val all = Kind.values().flatMap { PortraitPicker.portraitsFor(it) }
        assertEquals(all.size, all.toSet().size)
        assertEquals(PortraitPicker.ALL.toSet(), all.toSet())
        assertFalse(10 in all)
        assertFalse(21 in all)
    }

    @Test fun `a sender always gets the same portrait and never a removed one`() {
        for ((name, address) in ordinarySenders()) {
            val a = PortraitPicker.portraitFor(name, address)
            assertEquals(a, PortraitPicker.portraitFor(name, address))
            assertTrue(a in PortraitPicker.ALL)
        }
    }

    @Test fun `senders get a portrait of their kind`() {
        assertEquals(Kind.DELIVERY, PortraitPicker.kindOf("PARCEL FOX", "PARCELFOX"))
        assertEquals(Kind.DELIVERY, PortraitPicker.kindOf(null, "Royal Mail"))
        assertEquals(Kind.BANKING, PortraitPicker.kindOf("MONZO", "MONZO"))
        assertEquals(Kind.BANKING, PortraitPicker.kindOf(null, "HSBC"))
        assertEquals(Kind.FINANCE, PortraitPicker.kindOf(null, "CreditShark"))
        assertEquals(Kind.FINANCE, PortraitPicker.kindOf("PayPal", "PayPal"))
        assertEquals(Kind.JUNK, PortraitPicker.kindOf(null, "GarrisonBET"))
        assertEquals(Kind.JUNK, PortraitPicker.kindOf("+44 7700 900142", "+447700900142", spam = true))
        assertEquals(Kind.ADVERT, PortraitPicker.kindOf("NEON MART", "NEONMART SHOP"))
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf("Pinkie", "+447700900111"))
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf("Elizabeth", "+447700900111"))
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf("Mum", "+447700900111"))

        assertTrue(PortraitPicker.portraitFor("PARCEL FOX", "PARCELFOX") in PortraitPicker.portraitsFor(Kind.DELIVERY))
        assertTrue(PortraitPicker.portraitFor("MONZO", "MONZO") in PortraitPicker.portraitsFor(Kind.BANKING))
        assertTrue(PortraitPicker.portraitFor(null, "CreditShark") in PortraitPicker.portraitsFor(Kind.FINANCE))
        assertTrue(PortraitPicker.portraitFor(null, "GarrisonBET") in PortraitPicker.portraitsFor(Kind.JUNK))
    }

    @Test fun `glued brand sender ids get their kind`() {
        val delivery = listOf("DPDGroup", "DPD", "RoyalMail", "ROYALMAIL", "Evri", "EvriUK", "HermesUK", "InPost", "Yodel", "Parcelforce")
        delivery.forEach { assertEquals(it, Kind.DELIVERY, PortraitPicker.kindOf(it, it)) }
        delivery.forEach { assertEquals(it, Kind.DELIVERY, PortraitPicker.kindOf(null, it)) }
        listOf("HSBCUK", "BarclaysUK", "LloydsBank", "NatWest", "Monzo").forEach { assertEquals(it, Kind.BANKING, PortraitPicker.kindOf(it, it)) }
        listOf("PayPalUK", "CreditShark", "Klarna").forEach { assertEquals(it, Kind.FINANCE, PortraitPicker.kindOf(it, it)) }
        listOf("GarrisonBET", "FreezeSpins").forEach { assertEquals(it, Kind.JUNK, PortraitPicker.kindOf(it, it)) }
        // Saved people keep people portraits
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf("Elizabeth", "+447700900111"))
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf("Sam Smith", "+447700900112"))
    }

    @Test fun `latest message content matches ordinary numbers to a kind`() {
        val n = "+447700900321"
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf(null, n))
        assertEquals(Kind.DELIVERY, PortraitPicker.kindOf(null, n, content = "Your parcel is out for delivery today"))
        assertEquals(Kind.BANKING, PortraitPicker.kindOf(null, n, content = "Your verification code is 482913"))
        assertEquals(Kind.FINANCE, PortraitPicker.kindOf(null, n, content = "Your loan payment is due on Friday"))
        assertEquals(Kind.JUNK, PortraitPicker.kindOf(null, n, content = "Congratulations! You have won a prize, claim now"))
        assertEquals(Kind.ADVERT, PortraitPicker.kindOf(null, n, content = "Big sale this weekend, 20% off everything"))
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf(null, n, content = "See you at six"))
        // Saved contacts stay people whatever the message says
        assertEquals(Kind.PEOPLE, PortraitPicker.kindOf("Jordan", n, content = "Your parcel is out for delivery today"))
        // The sender's own kind wins over the content
        assertEquals(Kind.DELIVERY, PortraitPicker.kindOf(null, "DPDGroup", content = "Your verification code is 482913"))
        val p = PortraitPicker.portraitFor(null, n, content = "Your parcel is out for delivery today")
        assertTrue(p in PortraitPicker.portraitsFor(Kind.DELIVERY))
        assertEquals(p, PortraitPicker.portraitFor(null, n, content = "Your parcel is out for delivery today"))
    }
}
