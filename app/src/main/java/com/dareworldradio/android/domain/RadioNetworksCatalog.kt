// Dare World Radio — Original software by Darko Tadić – Dare
// Copyright (C) 2026 Darko Tadić – Dare
// SPDX-License-Identifier: GPL-3.0-only
// Do not remove this copyright notice. See LICENSE, COPYRIGHT, and NOTICE.

package com.dareworldradio.android.domain

import com.dareworldradio.android.domain.model.RadioStation

data class RadioNetworkDefinition(
    val id: String,
    val displayName: String,
    val region: String,
    val namePrefixes: List<String>,
    val countryFilter: List<String> = emptyList(),
)

/**
 * Organizes real catalog stations into Radio Networks (inspired by Tapin Radio),
 * displaying only networks that have verified, playable channels in the catalog.
 */
object RadioNetworksCatalog {
    val knownNetworks: List<RadioNetworkDefinition> = listOf(
        RadioNetworkDefinition("radio-aktual", "Radio Aktual", "Slovenia", listOf("Radio Aktual")),
        RadioNetworkDefinition("radio-s", "Radio S", "Serbia", listOf("Radio S", "Radio S1", "Radio S2", "Radio S3", "Radio S4"), listOf("Serbia")),
        RadioNetworkDefinition("naxi-radio", "Naxi Radio", "Serbia", listOf("Naxi "), listOf("Serbia")),
        RadioNetworkDefinition("rts-radio-beograd", "RTS – Radio Beograd", "Serbia", listOf("Radio Beograd", "RTS "), listOf("Serbia")),
        RadioNetworkDefinition("play-radio", "Play Radio", "Serbia", listOf("Play Radio", "PLAY Radio"), listOf("Serbia")),
        RadioNetworkDefinition("tdi-radio", "TDI Radio", "Serbia", listOf("TDI Radio", "TDI "), listOf("Serbia")),
        RadioNetworkDefinition("karolina-jat", "Radio Karolina / JAT", "Serbia", listOf("Radio Karolina", "Radio JAT", "Radio Jat"), listOf("Serbia")),
        RadioNetworkDefinition("hrt-radio", "HRT – Hrvatski radio", "Croatia", listOf("HRT ", "HR 1", "HR 2", "HR 3", "Radio Sljeme", "Radio Rijeka", "Radio Split", "Radio Osijek", "Radio Zadar", "Radio Pula", "Radio Dubrovnik"), listOf("Croatia")),
        RadioNetworkDefinition("antena-network", "Antena Radio", "EX-YU", listOf("Antena "), listOf("Croatia", "Slovenia", "Serbia", "Bosnia and Herzegovina", "Montenegro")),
        RadioNetworkDefinition("otvoreni-radio", "Otvoreni Radio", "Croatia", listOf("Otvoreni"), listOf("Croatia")),
        RadioNetworkDefinition("bravo-narodni", "Bravo! / Narodni", "Croatia", listOf("Bravo!", "Narodni"), listOf("Croatia")),
        RadioNetworkDefinition("radio-dalmacija", "Radio Dalmacija", "Croatia", listOf("Radio Dalmacija", "RADIO DALMACIJA"), listOf("Croatia")),
        RadioNetworkDefinition("rtv-slovenija", "RTV Slovenija", "Slovenia", listOf("Radio Prvi", "Val 202", "Radio Ars", "Radio Si", "Radio Koper", "Radio Maribor", "RTV Slovenija"), listOf("Slovenia")),
        RadioNetworkDefinition("radio-1-si", "Radio 1 Slovenija", "Slovenia", listOf("Radio 1"), listOf("Slovenia")),
        RadioNetworkDefinition("radio-capris", "Radio Capris", "Slovenia", listOf("Radio Capris"), listOf("Slovenia")),
        RadioNetworkDefinition("bhrt", "BHRT – BH Radio", "Bosnia and Herzegovina", listOf("BH Radio", "BHRT"), listOf("Bosnia and Herzegovina")),
        RadioNetworkDefinition("rsg-antena-ba", "RSG / Antena Sarajevo", "Bosnia and Herzegovina", listOf("RSG ", "Radio Stari Grad", "Antena Sarajevo"), listOf("Bosnia and Herzegovina")),
        RadioNetworkDefinition("rtcg", "RTCG – Radio Crne Gore", "Montenegro", listOf("Radio Crne Gore", "RCG "), listOf("Montenegro")),
        RadioNetworkDefinition("mrt", "MRT – Makedonsko Radio", "North Macedonia", listOf("MRT ", "Makedonsko Radio", "Radio Skopje"), listOf("North Macedonia")),
        RadioNetworkDefinition("kanal-77", "Radio Kanal 77", "North Macedonia", listOf("Kanal 77", "Radio Kanal 77"), listOf("North Macedonia")),
        RadioNetworkDefinition("rock-radio", "Rock Radio", "EX-YU", listOf("Rock Radio"), listOf("Serbia", "Slovenia", "Croatia", "Bosnia and Herzegovina")),
        RadioNetworkDefinition("bbc-radio", "BBC Radio", "United Kingdom", listOf("BBC Radio", "BBC World")),
        RadioNetworkDefinition("somafm", "SomaFM", "International", listOf("SomaFM")),
        RadioNetworkDefinition("radioparadise", "Radio Paradise", "International", listOf("Radio Paradise")),
    )

    fun matchesNetwork(station: RadioStation, network: RadioNetworkDefinition): Boolean {
        val name = station.name.trim()
        if (name.isEmpty()) return false
        if (network.countryFilter.isNotEmpty() &&
            network.countryFilter.none { it.equals(station.country, ignoreCase = true) }
        ) {
            return false
        }
        return network.namePrefixes.any { prefix ->
            name.startsWith(prefix, ignoreCase = true) ||
                name.contains("- $prefix", ignoreCase = true)
        }
    }
}
