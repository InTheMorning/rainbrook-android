package org.rainbrook.rainbrook

/**
 * One station of the station list. Rainbrook ADR 0017 is the example of the station data. The list is fixed in the
 * code (task hls-001). The media item of a station has the station [id] as its media ID.
 */
data class Station(val id: String, val name: String, val streamUrl: String, val relayAddress: String) {
    companion object {
        val all = listOf(
            Station(
                "heycitizen",
                "HeyCitizen",
                "https://bastone.heycitizen.xyz/stream",
                "https://api.musicindex.org/v1/liveitems/DFnUwDM1mzcljaF4pI9Q6w",
            ),
            // Its HLS segments carry the musicindex segment frame (Rainbrook ADR 0030).
            Station(
                "heycitizens-test-radio",
                "HeyCitizen Test Radio",
                "https://radio.heycitizen.xyz/hls/heycitizens_test_radio/live.m3u8",
                "https://api.musicindex.org/v1/liveitems/Nx7Pcae5FVqzwZtMDZiXFw",
            ),
        )

        fun byId(id: String?): Station? = all.firstOrNull { it.id == id }
    }
}
