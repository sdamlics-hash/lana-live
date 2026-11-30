package ai.dreibus.lanalive
import org.junit.Assert.*
import org.junit.Test
class LanaConversationRuntimeTest {
    @Test fun tenTurnsPreserveAcceptedContextAcrossRecreationWithoutDuplicateRequests() {
        val disk = mutableMapOf<String,String>()
        var ledger = LanaLegacyHistory({ disk[it] },{ key, raw -> disk[key]=raw; true })
        val transport = Transport(); val speaker = Speaker()
        val runtime = LanaConversationRuntime(transport,speaker,{ req, answer -> ledger.commit("session",req.question,answer) })
        repeat(10) { index ->
            val previous = ledger.snapshot("session")
            if (index > 0) assertEquals("answer $index",previous.last().content)
            val turn = index+1
            runtime.ask(LanaRuntimeRequest("https://example.invalid","secret","id","question $turn","prompt $turn",true,emptyList()),voice(),turn.toLong())
            val callback = transport.callbacks.last()
            callback("answer $turn",null); callback("duplicate",null)
            speaker.started!!(); speaker.complete!!(null)
            assertEquals(LanaConversationRuntime.Phase.READY,runtime.snapshot.phase)
            if (turn == 5) ledger = LanaLegacyHistory({ disk[it] },{ key, raw -> disk[key]=raw; true })
        }
        assertEquals(10,transport.callbacks.size); assertEquals(10,speaker.calls)
        val restored = LanaLegacyHistory({ disk[it] },{ _, _ -> true }).snapshot("session")
        assertEquals(16,restored.size); assertEquals("question 3",restored.first().content)
        assertEquals("answer 10",restored.last().content)
    }
    @Test fun localErrorSpeechNeverRetriesModelAndCanFailWithoutLooping() {
        val transport=Transport();val speaker=Speaker();val runtime=LanaConversationRuntime(transport,speaker)
        var announced=false
        runtime.observe {
            if (it.phase == LanaConversationRuntime.Phase.ERROR && !announced) {
                announced=true
                runtime.say("Ошибка связи",LanaRuntimeVoice(true,false,"","","",1f),it.clientTicket)
            }
        }
        runtime.ask(request(),voice(),1)
        transport.callbacks.single()(null,"network failure")
        assertEquals(1,speaker.calls)
        speaker.complete!!("system voice unavailable")
        assertEquals(1,transport.callbacks.size); assertEquals(1,speaker.calls)
        assertEquals(LanaConversationRuntime.Phase.ERROR,runtime.snapshot.phase)
    }


    private class SpeechConnection(
        val headerHook: () -> Unit = {},
        val readHook: () -> Unit = {}
    ) : javax.net.ssl.HttpsURLConnection(java.net.URL("https://example.invalid")) {
        var connects = 0; var closes = 0; var bodyReads = 0
        override fun connect() { connects++ }
        override fun disconnect() { closes++ }
        override fun usingProxy() = false
        override fun getCipherSuite() = "test"
        override fun getLocalCertificates(): Array<java.security.cert.Certificate>? = null
        override fun getServerCertificates(): Array<java.security.cert.Certificate> = emptyArray()
        override fun getOutputStream() = java.io.ByteArrayOutputStream()
        override fun getResponseCode(): Int { headerHook(); return 200 }
        override fun getContentType() = "audio/mpeg"
        override fun getInputStream(): java.io.InputStream {
            bodyReads++
            return object : java.io.ByteArrayInputStream(byteArrayOf(1,2,3)) {
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    readHook()
                    return super.read(b,off,len)
                }
                override fun read(b: ByteArray): Int = read(b,0,b.size)
            }
        }
    }
    private fun speech(cancel: LanaHttpCancellation, factory: (java.net.URL) -> javax.net.ssl.HttpsURLConnection) =
        LanaSpeechClient.audio("https://example.invalid","x".repeat(32),"Привет",factory,cancel)
    @Test fun stoppedSpeechBeforeDispatchDoesNotOpenConnection() {
        val cancel = LanaHttpCancellation(); cancel.cancel(); var opens = 0
        try { speech(cancel) { opens++; SpeechConnection() }; fail() }
        catch (_: java.io.InterruptedIOException) {}
        assertEquals(0,opens)
    }
    @Test fun stoppedSpeechDuringHeadersDoesNotReadAudio() {
        val cancel = LanaHttpCancellation()
        val conn = SpeechConnection(headerHook = { cancel.cancel() })
        try { speech(cancel) { conn }; fail() }
        catch (_: java.io.InterruptedIOException) {}
        assertEquals(1,conn.connects); assertEquals(0,conn.bodyReads); assertTrue(conn.closes >= 1)
    }
    @Test fun stoppedSpeechDuringReadCannotReturnStaleAudio() {
        val cancel = LanaHttpCancellation()
        val conn = SpeechConnection(readHook = { cancel.cancel() })
        try { speech(cancel) { conn }; fail() }
        catch (_: java.io.InterruptedIOException) {}
        assertEquals(1,conn.bodyReads); assertTrue(conn.closes >= 1)
    }
    @Test fun nextSpeechUsesIndependentConnectionAfterStop() {
        val stopped = LanaHttpCancellation(); stopped.cancel()
        val fresh = LanaHttpCancellation(); val conn = SpeechConnection()
        assertArrayEquals(byteArrayOf(1,2,3),speech(fresh) { conn })
        assertEquals(1,conn.connects); assertEquals(1,conn.closes)
        fresh.cancel(); assertEquals(1,conn.closes)
    }

    @Test fun twentyFiveTurnsRecoverFromNetworkAndSpeechFailureWithoutDuplicatePaidRequests() {
        val t = Transport(); val s = Speaker(); var commits = 0
        val r = LanaConversationRuntime(t,s,{ _,_ -> commits++; true })
        var expectedCommits = 0; var expectedSpeech = 0
        repeat(25) { index ->
            val ticket = (index+1).toLong()
            r.ask(request(),voice(),ticket)
            val reply = t.callbacks.last()
            if (index % 5 == 1) {
                reply(null,"network failure")
                reply("stale",null)
                assertEquals(LanaConversationRuntime.Phase.ERROR,r.snapshot.phase)
                assertTrue(r.snapshot.answer.isBlank())
            } else {
                val answer = "answer $ticket"
                reply(answer,null); expectedCommits++; expectedSpeech++
                val complete = s.complete!!
                s.started!!()
                if (index % 5 == 3) {
                    complete("audio failed")
                    assertEquals(LanaConversationRuntime.Phase.ERROR,r.snapshot.phase)
                } else {
                    complete(null)
                    assertEquals(LanaConversationRuntime.Phase.READY,r.snapshot.phase)
                }
                complete("late callback")
                assertEquals(answer,r.snapshot.answer)
            }
            assertEquals(index+1,t.callbacks.size)
            assertEquals(expectedCommits,commits)
            assertEquals(expectedSpeech,s.calls)
            assertEquals(ticket,r.snapshot.clientTicket)
        }
        assertEquals(20,commits)
        assertEquals(20,s.calls)
    }
    private class Transport : LanaConversationRuntime.Transport {
        val callbacks = mutableListOf<(String?,String?)->Unit>(); var cancellations = 0
        override fun ask(request: LanaRuntimeRequest, complete: (String?,String?)->Unit): LanaConversationRuntime.Cancel {
            callbacks.add(complete); return LanaConversationRuntime.Cancel { cancellations++ }
        }
    }
    private class Speaker : LanaConversationRuntime.Speaker {
        var complete: ((String?)->Unit)? = null; var started: (()->Unit)? = null; var calls=0; var cancellations=0
        override fun speak(text:String,voice:LanaRuntimeVoice,started:()->Unit,complete:(String?)->Unit):LanaConversationRuntime.Cancel {
            calls++; this.complete=complete; this.started=started; return LanaConversationRuntime.Cancel { cancellations++ }
        }
    }
    private fun request()=LanaRuntimeRequest("https://example.invalid","secret","id","question","prompt",true,listOf("chosen"))
    private fun voice(enabled:Boolean=true)=LanaRuntimeVoice(enabled,true,"https://example.invalid","secret","",1f)
    @Test fun answerIsAcceptedBeforeAudioAndFinalEventsAreConsumedOnce() {
        val t=Transport();val s=Speaker();var commits=0;val r=LanaConversationRuntime(t,s,{_,_-> commits++;true})
        r.ask(request(),voice(),7);assertEquals(LanaConversationRuntime.Phase.THINKING,r.snapshot.phase)
        t.callbacks[0]("answer",null);assertEquals(1,commits);assertEquals(1,s.calls)
        t.callbacks[0]("duplicate",null);assertEquals(1,commits);assertEquals(1,s.calls)
        s.started!!();assertEquals(LanaConversationRuntime.Phase.SPEAKING,r.snapshot.phase)
        s.complete!!(null);assertEquals(LanaConversationRuntime.Phase.READY,r.snapshot.phase)
        s.complete!!("late failure");assertEquals(LanaConversationRuntime.Phase.READY,r.snapshot.phase)
    }
    @Test fun stopRejectsLateNetworkAnswerWithoutPersistenceOrSpeech() {
        val t=Transport();val s=Speaker();var commits=0;val r=LanaConversationRuntime(t,s,{_,_-> commits++;true})
        r.ask(request(),voice(),7);r.stop();t.callbacks[0]("late",null)
        assertEquals(0,commits);assertEquals(0,s.calls);assertEquals(1,t.cancellations)
        assertEquals(LanaConversationRuntime.Phase.STOPPED,r.snapshot.phase)
    }
    @Test fun stoppedSpeechCannotReturnToListeningOrReady() {
        val t=Transport();val s=Speaker();val r=LanaConversationRuntime(t,s)
        r.say("local answer",voice(),3);val done=s.complete!!;r.stop();done(null)
        assertEquals(1,s.cancellations);assertEquals(LanaConversationRuntime.Phase.STOPPED,r.snapshot.phase)
    }
    @Test fun observerCanDetachAndReattachWithoutRepeatingRequest() {
        val t=Transport();val s=Speaker();val r=LanaConversationRuntime(t,s)
        var events=0;r.observe {events++};r.ask(request(),voice(false),7);r.observe(null)
        t.callbacks[0]("saved answer",null);val before=events
        r.observe {events++;assertEquals("saved answer",it.answer)}
        assertEquals(before+1,events);assertEquals(1,t.callbacks.size);assertEquals(0,s.calls)
    }
    @Test fun networkFailureDoesNotRetryAndVoiceFailureKeepsAnswer() {
        val t=Transport();val s=Speaker();val r=LanaConversationRuntime(t,s)
        r.ask(request(),voice(),1);t.callbacks[0](null,"network failed")
        assertEquals(1,t.callbacks.size);assertEquals(0,s.calls);assertEquals(LanaConversationRuntime.Phase.ERROR,r.snapshot.phase)
        r.say("visible answer",voice(),2);s.complete!!("audio failed")
        assertEquals("visible answer",r.snapshot.answer);assertEquals("audio failed",r.snapshot.error)
    }
    @Test fun textOnlyAndFailedContextSaveAreReportedTruthfully() {
        val t=Transport();val s=Speaker();val r=LanaConversationRuntime(t,s,{_,_->false})
        r.ask(request(),voice(false),7);t.callbacks[0]("answer",null)
        assertTrue(r.snapshot.textOnly);assertFalse(r.snapshot.contextSaved);assertEquals(0,s.calls)
        assertEquals(LanaConversationRuntime.Phase.READY,r.snapshot.phase)
    }
    @Test fun replacingRequestCannotAllowOldResultIntoNewTurn() {
        val t=Transport();val s=Speaker();val r=LanaConversationRuntime(t,s)
        r.ask(request(),voice(false),1);r.ask(request(),voice(false),2)
        t.callbacks[0]("old",null);assertEquals("",r.snapshot.answer)
        t.callbacks[1]("new",null);assertEquals("new",r.snapshot.answer);assertEquals(2L,r.snapshot.clientTicket)
    }
    @Test fun credentialsNeverAppearInConfigurationToString() {
        assertFalse(request().toString().contains("secret"));assertFalse(voice().toString().contains("secret"))
    }
    @Test fun synchronousTransportAndSpeakerCallbacksDoNotLeaveStaleCancellation() {
        var cancelled=0
        val t=object:LanaConversationRuntime.Transport {
            override fun ask(request:LanaRuntimeRequest,complete:(String?,String?)->Unit):LanaConversationRuntime.Cancel {complete("answer",null);return LanaConversationRuntime.Cancel{cancelled++}}
        }
        val s=object:LanaConversationRuntime.Speaker {
            override fun speak(text:String,voice:LanaRuntimeVoice,started:()->Unit,complete:(String?)->Unit):LanaConversationRuntime.Cancel {started();complete(null);return LanaConversationRuntime.Cancel{cancelled++}}
        }
        val r=LanaConversationRuntime(t,s);r.ask(request(),voice(),5)
        assertEquals(LanaConversationRuntime.Phase.READY,r.snapshot.phase);assertEquals(2,cancelled)
        r.stop();assertEquals(2,cancelled)
    }
    @Test fun throwingTransportAndSpeakerBecomeErrorsWithoutLosingText() {
        val t=object:LanaConversationRuntime.Transport {
            override fun ask(request:LanaRuntimeRequest,complete:(String?,String?)->Unit):LanaConversationRuntime.Cancel {throw IllegalStateException("private provider detail")}
        }
        val s=object:LanaConversationRuntime.Speaker {
            override fun speak(text:String,voice:LanaRuntimeVoice,started:()->Unit,complete:(String?)->Unit):LanaConversationRuntime.Cancel {throw IllegalStateException("private device detail")}
        }
        val r=LanaConversationRuntime(t,s);r.ask(request(),voice(),1)
        assertEquals(LanaConversationRuntime.Phase.ERROR,r.snapshot.phase);assertFalse(r.snapshot.error!!.contains("private"))
        r.say("answer survives",voice(),2)
        assertEquals(LanaConversationRuntime.Phase.ERROR,r.snapshot.phase);assertEquals("answer survives",r.snapshot.answer)
    }
    @Test fun stopFromObserverBeforeDispatchDoesNotCallTransport() {
        val t=Transport();val s=Speaker();val r=LanaConversationRuntime(t,s)
        r.observe { if(it.phase==LanaConversationRuntime.Phase.THINKING) r.stop() }
        r.ask(request(),voice(),1);assertEquals(0,t.callbacks.size)
        assertEquals(LanaConversationRuntime.Phase.STOPPED,r.snapshot.phase)
    }
}
