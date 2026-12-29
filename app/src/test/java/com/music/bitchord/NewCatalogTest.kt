package com.music.bitchord

import com.music.bitchord.data.NewCatalog
import com.music.bitchord.data.NewLayout
import com.music.bitchord.data.newPageLabel
import org.junit.Assert.*
import org.junit.Test

class NewCatalogTest {
    private fun parse(sections: String) = NewCatalog.parse(
        """<script type="application/json" id="serialized-server-data">{"data":[{"data":{"sections":[$sections]}}]}</script>"""
    )

    private val art = """"artwork":{"dictionary":{"url":"https://is1-ssl.mzstatic.com/image/thumb/a/{w}x{h}{c}.{f}"}}"""
    private val playlist = """"contentDescriptor":{"kind":"playlist","url":"https://music.apple.com/in/playlist/example/pl.1"}"""
    private val song = """{"title":"Track","artistName":"Artist","rankingText":"4","duration":172000,
        "contentDescriptor":{"kind":"song","url":"https://music.apple.com/in/album/example/1?i=4"},$art}"""

    @Test fun editorialBrandingLeavesRealArtistNamesAndCatalogUrlsAlone() {
        assertEquals("Tamil", "Apple Music Tamil".newPageLabel())
        assertEquals("Exclusives", "Only on Apple Music".newPageLabel())
        assertEquals("Exclusives", "Only on AKMusic".newPageLabel())
        assertEquals("Fiona Apple", "Fiona Apple".newPageLabel())
        assertEquals(NewCatalog.HOME, NewCatalog.HOME.newPageLabel())
    }

    @Test fun removesServiceCreditsAndKeepsDescriptiveCopy() {
        for (brand in listOf("Apple Music", "Music", "AKMusic", "AK Music", "APPLE MUSIC")) {
            assertEquals("", brand.newPageLabel())
            assertEquals("Dance", "$brand Dance".newPageLabel())
            assertEquals("The end-of-year charts", "$brand’s end-of-year charts".newPageLabel())
            assertEquals("Live Sessions", "Live Sessions on $brand".newPageLabel())
            assertEquals("RAYE’s Set List", "RAYE’s $brand Set List".newPageLabel())
        }
        assertEquals("Music", "Music".newPageLabel())
        assertEquals("AK Musical", "AK Musical".newPageLabel())
    }

    @Test fun shelvesKeepOrderAndRowCounts() {
        val page = parse("""
            {"itemKind":"flowcaseLockup","items":[{"title":"Featured",$art,$playlist}]},
            {"itemKind":"squareLockup","presentation":{"layout":{"numberOfRows":2}},
             "header":{"item":{"titleLink":{"title":"Updated Playlists","url":"/in/room/42"}}},
             "items":[{"titleLinks":[{"title":"First"}],"subtitleLinks":[{"title":"Editor"}],$art,$playlist}]},
            {"itemKind":"unknown"},
            {"itemKind":"trackLockup","items":[$song]}
        """)
        assertEquals(listOf(NewLayout.FEATURE, NewLayout.COVERS, NewLayout.SONGS), page.shelves.map { it.layout })
        assertEquals(listOf(1, 2, 4), page.shelves.map { it.rows })
        assertTrue(page.shelves.first().items.first().image!!.endsWith("720x480sr.webp"))
        val shelf = page.shelves[1]
        assertEquals("https://music.apple.com/in/room/42", shelf.room)
        assertEquals("Editor", shelf.items.single().credit)
        assertTrue(shelf.items.single().image!!.endsWith("360x360cc.webp"))
    }

    @Test fun playlistKeepsArtworkDescriptionAndChartRanks() {
        val page = parse("""
            {"itemKind":"containerDetailHeaderLockup","items":[{"title":"Chart",$playlist,$art,
                "modalPresentationDescriptor":{"paragraphText":"Daily list"},
                "tallArtwork":{"dictionary":{"bgColor":"115588","url":"https://is1-ssl.mzstatic.com/tall/{w}x{h}bb.{f}"}}}]},
            {"itemKind":"trackLockup","items":[$song]},
            {"itemKind":"bubbleLockup","items":[]}
        """)
        assertEquals("Daily list", page.header?.description)
        assertEquals("115588", page.header?.color)
        assertTrue(page.header!!.image!!.endsWith("768x1024bb.webp"))
        assertTrue(page.header.tallHero)
        val track = page.shelves.single().items.single()
        assertEquals("4", track.rank)
        assertEquals(172, track.duration)
        assertEquals("Artist", track.credit)
    }

    private val motionBase = "https://mvod.itunes.apple.com/itunes-assets/HLSMusic211/v4/"

    private fun motionHeader(tall: String?, square: String?) = parse("""
        {"itemKind":"containerDetailHeaderLockup","items":[{"title":"Top 100",$playlist,$art,
            "tallVideoArtwork":{"dictionary":{"motionDetailTall":{"video":"$tall"}}},
            "videoArtwork":{"dictionary":{"motionDetailSquare":{"video":"$square"}}}
        }]}
    """).header!!

    @Test fun originalPortraitLoopHasSquareDecoderFallback() {
        val portrait = motionBase + "tall.m3u8"
        val square = motionBase + "square.m3u8"
        val cover = motionHeader(portrait, square).motionArtwork()!!
        assertEquals(portrait, cover.url)
        assertEquals(portrait, cover.portraitUrl)
        assertEquals(square, cover.fallbackUrl)
        assertNull(motionHeader(portrait, portrait).motionArtwork()!!.fallbackUrl)
        assertEquals(square, motionHeader(null, square).motionArtwork()!!.url)
        assertNull(motionHeader(null, square).motionArtwork()!!.fallbackUrl)
    }

    @Test fun squareAlbumArtworkWorksWithoutPortraitOrTrackPreview() {
        val square = motionBase + "album.m3u8"
        val header = parse("""
            {"itemKind":"containerDetailHeaderLockup","items":[{"title":"Album",$art,
                "contentDescriptor":{"kind":"album","url":"https://music.apple.com/in/album/example/1"},
                "tallVideoArtwork":null,
                "videoArtwork":{"dictionary":{"motionDetailSquare":{"video":"$square"}}}
            }]}
        """).header!!
        assertEquals(square, header.motionArtwork()!!.url)
        assertNull(header.motionArtwork()!!.portraitUrl)
    }

    @Test fun missingOrUnrelatedVideosLeaveTheStillImageInPlace() {
        val unsafe = "https://mvod.itunes.apple.com.example.org/itunes-assets/wrong.m3u8"
        val header = motionHeader(unsafe, motionBase + "preview.m4a")
        assertNull(header.motionArtwork())
        assertNotNull(header.image)
        val page = parse("""
            {"itemKind":"squareLockup","items":[{"title":"Preview",$playlist,$art,
                "videoArtwork":{"dictionary":{"motionDetailSquare":{"video":"${motionBase}ignored.m3u8"}}}}]}
        """)
        assertNull(page.shelves.single().items.single().motionArtwork())
    }

    @Test fun missingAndUnrelatedLinksAreSkipped() {
        val page = parse("""{"itemKind":"trackLockup","items":[null,{},$song,
            {"title":"Other","contentDescriptor":{"url":"https://music.apple.com.other.example/in/foo"}}]}""")
        assertEquals(1, page.shelves.single().items.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun unexpectedResponseDoesNotReplaceCachedPage() {
        NewCatalog.parse("<html>Unavailable</html>")
    }
}
