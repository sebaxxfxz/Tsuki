package com.example.tsuki.network

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioBatchParserTest {

    private val client = TSukiInnerTubeClient()

    @Test
    fun parsesInitialRadioPanelAndContinuationToken() {
        val json = Json.parseToJsonElement(
            """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [{
                        "tabRenderer": {
                          "content": {
                            "musicQueueRenderer": {
                              "content": {
                                "playlistPanelRenderer": {
                                  "contents": [
                                    {
                                      "playlistPanelVideoRenderer": {
                                        "videoId": "aaaaaaaaaaa",
                                        "title": {"runs": [{"text": "Track A"}]},
                                        "shortBylineText": {"runs": [{"text": "Artist A"}]}
                                      }
                                    },
                                    {
                                      "automixPlaylistVideoRenderer": {
                                        "navigationEndpoint": {"watchEndpoint": {"playlistId": "RDAMVMaaaaaaaaaaa"}}
                                      }
                                    }
                                  ],
                                  "continuations": [
                                    {"nextRadioContinuationData": {"continuation": "radio_tok_1"}}
                                  ]
                                }
                              }
                            }
                          }
                        }
                      }]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        val (batch, automix) = client.parseWatchNextRadioBatch(json)
        assertEquals(1, batch.tracks.size)
        assertEquals("aaaaaaaaaaa", batch.tracks.first().videoId)
        assertEquals("radio_tok_1", batch.continuation)
        assertEquals("RDAMVMaaaaaaaaaaa", automix)
    }

    @Test
    fun parsesPlaylistPanelContinuationBatch() {
        val json = Json.parseToJsonElement(
            """
            {
              "continuationContents": {
                "playlistPanelContinuation": {
                  "contents": [
                    {
                      "playlistPanelVideoRenderer": {
                        "videoId": "bbbbbbbbbbb",
                        "title": {"runs": [{"text": "Track B"}]},
                        "shortBylineText": {"runs": [{"text": "Artist B"}]}
                      }
                    }
                  ],
                  "continuations": [
                    {"nextContinuationData": {"continuation": "radio_tok_2"}}
                  ]
                }
              }
            }
            """.trimIndent()
        )
        val (batch, automix) = client.parseWatchNextRadioBatch(json)
        assertEquals(1, batch.tracks.size)
        assertEquals("bbbbbbbbbbb", batch.tracks.first().videoId)
        assertEquals("radio_tok_2", batch.continuation)
        assertNull(automix)
    }
}
