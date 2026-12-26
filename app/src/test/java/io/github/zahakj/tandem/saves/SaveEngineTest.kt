package io.github.zahakj.tandem.saves

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The decisions, one by one, between made-up devices and a made-up PC. */
class SaveEngineTest {
    private fun World.two() = device("Thor") to device("Deck")

    @Test fun nothingAnywhere() {
        val w = World(); val (a, _) = w.two()
        assertEquals(Outcome.Nothing, a.sync())
        assertEquals(listOf(SaveEngine.MARKER), w.pc.drive.keys.toList())
    }

    @Test fun firstUploadThenTheOtherDeviceGetsIt() {
        val w = World(); val (a, b) = w.two()
        val s = a.play()
        assertEquals(Outcome.Uploaded(s), a.sync())
        assertEquals(Outcome.Same(s), a.sync())
        assertEquals(Outcome.Downloaded(s, null), b.sync())
        assertEquals("the same save under the other account's id", s, b.live())
        assertTrue(b.disk.drive.keys.any { it.startsWith("emu/save/${b.account}/0100/${b.account}/") })
        assertFalse("no id of the other device anywhere here", b.disk.drive.keys.any { a.account in it })
        assertFalse("no id of any device on the PC", w.pc.drive.keys.any { a.account in it || b.account in it })
        assertEquals(Outcome.Same(s), b.sync())
    }

    @Test fun changesTravelBothWaysAndTheReplacedSaveIsKept() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val s2 = b.play()
        assertEquals(Outcome.Uploaded(s2), b.sync())
        assertEquals(Outcome.Downloaded(s2, s1), a.sync())
        assertEquals(s2, a.live())
        assertEquals(listOf(s1), a.backups())
        assertTrue(s1 in w.onPc())
    }

    @Test fun bothChangedIsAQuestionAndNothingMoves() {
        val w = World(); val (a, b) = w.two()
        a.play(); a.sync(); b.sync()
        val sa = a.play(); val sb = b.play()
        assertEquals(Outcome.Uploaded(sa), a.sync())
        val q = b.sync() as Outcome.Conflict
        assertEquals(sb, q.mine!!.hash); assertEquals(listOf(sa), q.others.map { it.hash })
        assertEquals("Thor", q.others[0].device)
        assertEquals(sb, b.live())
        assertEquals("asking again changes nothing", q, b.sync())
        assertEquals(q, b.engine.look(b.game))
        // Keep the other: this device's save is kept on the PC and here, then replaced.
        assertEquals(Outcome.Downloaded(sa, sb), b.sync(Answer.KeepOther(q.id, q.others[0].claim!!)))
        assertEquals(sa, b.live())
        assertTrue(sb in b.backups()); assertTrue(sb in w.onPc())
        assertEquals(Outcome.Same(sa), a.sync())
        assertEquals(Outcome.Same(sa), b.sync())
    }

    @Test fun keepMineLeavesTheOtherAsAVersion() {
        val w = World(); val (a, b) = w.two()
        a.play(); a.sync(); b.sync()
        val sa = a.play(); val sb = b.play()
        a.sync()
        val q = b.sync() as Outcome.Conflict
        assertEquals(Outcome.Uploaded(sb), b.sync(Answer.KeepMine(q.id)))
        assertTrue(sa in w.onPc())
        assertEquals(Outcome.Downloaded(sb, sa), a.sync())
        assertTrue(sa in a.backups())
    }

    @Test fun anAnswerToAnotherQuestionIsNotUsed() {
        val w = World(); val (a, b) = w.two()
        a.play(); a.sync(); b.sync()
        a.play(); b.play(); a.sync()
        val q = b.sync() as Outcome.Conflict
        val later = b.play()
        val q2 = b.sync(Answer.KeepOther(q.id, q.others[0].claim!!)) as Outcome.Conflict
        assertNotEquals(q.id, q2.id)
        assertEquals(later, b.live())
    }

    @Test fun firstMeetingWithTwoDifferentSavesIsAQuestion() {
        val w = World(); val (a, b) = w.two()
        val sa = a.play(); val sb = b.play()
        a.sync()
        val q = b.sync() as Outcome.Conflict
        assertEquals(sb, q.mine!!.hash); assertEquals(sa, q.others.single().hash)
    }

    @Test fun firstMeetingWithTheSameSaveAgrees() {
        val w = World(); val (a, b) = w.two()
        val s = a.play(); a.sync(); b.sync()
        // The other device forgets everything it agreed on.
        b.disk.drive.keys.filter { it.startsWith("tandem/") }.forEach { b.disk.drive.remove(it) }
        assertEquals(Outcome.Same(s), b.sync())
    }

    @Test fun aMissingOrEmptySaveNeverRemovesTheOther() {
        val w = World(); val (a, b) = w.two()
        val s = a.play(); a.sync(); b.sync()
        // Gone here: it comes back from the PC, and the PC keeps it.
        b.disk.drive.keys.filter { it.startsWith("emu/") }.forEach { b.disk.drive.remove(it) }
        assertEquals(Outcome.Downloaded(s, null), b.sync())
        // Emptied here (every file there, nothing in them): the same.
        b.disk.drive.keys.filter { it.startsWith("emu/") }.forEach { b.disk.drive[it] = ByteArray(0) }
        assertEquals(Outcome.Downloaded(s, null), b.sync())
        assertEquals(s, b.live()); assertTrue(s in w.onPc())
    }

    @Test fun twoDevicesAtOnceBothStayAndBothAreAsked() {
        val w = World(); val (a, b) = w.two()
        a.play(); a.sync(); b.sync()
        val base = w.pc.calls
        a.play(); a.sync()
        val callsOfAnUpload = w.pc.calls - base
        // The other device uploads in the middle of every call of this one's upload, in turn.
        for (at in 1..callsOfAnUpload) {
            val w2 = World(); val (x, y) = w2.two()
            x.play(); x.sync(); y.sync()
            val sx = x.play(); val sy = y.play()
            val start = w2.pc.calls
            var theirs: Outcome? = null
            w2.pc.during = { n -> if (n == start + at) theirs = y.sync() }
            val ours = x.sync()
            w2.pc.during = null
            assertTrue("at $at both saves can be read whole", w2.readable().containsAll(listOf(sx, sy)))
            val again = listOf(x.sync(), y.sync())
            val all = listOf(ours, theirs!!) + again
            assertTrue("at $at someone is asked: $all", all.any { it is Outcome.Conflict })
            assertFalse("at $at nobody's save was replaced unasked: $all", all.any { it is Outcome.Downloaded })
            assertEquals(sx, x.live()); assertEquals(sy, y.live())
        }
    }

    @Test fun aLateClaimBelowTheTopIsStillAQuestion() {
        val w = World(); val (a, b) = w.two()
        a.play(); a.sync(); b.sync()
        val sb = b.play()
        // The other device looks, then this one publishes twice, then the other one's claim lands.
        var once = true
        w.pc.during = { if (once && w.pc.log.last().startsWith("write game-one/shared/claims/")) { once = false; a.play(); a.sync(); a.play(); a.sync() } }
        val out = b.sync()
        w.pc.during = null
        assertTrue("$out", out is Outcome.Conflict)
        assertTrue(a.sync() is Outcome.Conflict)
        assertEquals(sb, b.live())
    }

    @Test fun pruningKeepsTheNewestTwentyAndEveryUnansweredSide() {
        val w = World(); val (a, b) = w.two()
        val all = ArrayList<String>()
        repeat(30) { all += a.play(); assertTrue(a.sync() is Outcome.Uploaded) }
        assertEquals(all.takeLast(20).toSet(), w.onPc())
        assertEquals(20, w.pc.drive.keys.count { it.startsWith("game-one/shared/claims/") })
        assertEquals(20, w.pc.drive.keys.map { it.substringAfter("game-one/shared/saves/", "").substringBefore('/') }.filter { it.isNotEmpty() }.toSet().size)
        assertTrue(w.pc.drive.keys.none { it.startsWith("game-one/shared/gone/") })
        // A device that was away the whole time: its base is long pruned, so it is asked, not overwritten.
        val sb = b.play()
        val q = b.sync() as Outcome.Conflict
        assertEquals(sb, q.mine!!.hash)
        // Its side is published as a head and survives any number of later uploads until answered.
        b.sync(Answer.KeepOther(q.id, "0000000000000000"))
        val w2 = World(); val (x, y) = w2.two()
        x.play(); x.sync(); y.sync()
        val sy = y.play(); var first = true
        w2.pc.during = { if (first && w2.pc.log.last().startsWith("write game-one/shared/claims/")) { first = false; x.play(); x.sync() } }
        y.sync(); w2.pc.during = null
        repeat(30) { x.play(); x.sync() }
        assertTrue("the unanswered side is never pruned", sy in w2.onPc())
    }

    @Test fun replacedSavesHereAreKeptToTwentyButNeverTheOnlyCopy() {
        val w = World(); val (a, b) = w.two()
        a.play(); a.sync(); b.sync()
        repeat(25) { a.play(); a.sync(); assertTrue(b.sync() is Outcome.Downloaded) }
        assertEquals(20, b.backups().size)
        assertEquals(b.backups(), b.backups().filter { runCatching { b.calmGame.backup(it) }.isSuccess })
    }

    @Test fun aFullPcOrDeviceChangesNothing() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val s2 = a.play()
        val before = w.pc.copy().filterKeys { "/claims/" in it }
        w.pc.room = w.pc.drive.values.sumOf { it.size.toLong() } + 100
        assertEquals(Outcome.Full(onPc = true), a.sync())
        assertEquals(before, w.pc.copy().filterKeys { "/claims/" in it })
        assertEquals(setOf(s1), w.onPc())
        w.pc.room = Long.MAX_VALUE
        assertEquals(Outcome.Uploaded(s2), a.sync())
        assertTrue("nothing half written is left", w.pc.drive.keys.count { it.startsWith("game-one/shared/saves/") && it.endsWith("/manifest") } == 2)
        b.disk.room = b.disk.drive.values.sumOf { it.size.toLong() } + 100
        assertEquals(Outcome.Full(onPc = false), b.sync())
        assertEquals(s1, b.live())
        b.disk.room = Long.MAX_VALUE
        assertEquals(Outcome.Downloaded(s2, s1), b.sync())
    }

    @Test fun unsafePathsFromThePcAreRefusedWhole() {
        for (bad in listOf("user/../../escape.bin", "/abs.bin", "user/a\\b.bin", "user/con", "user/x/../y", "User/a.bin\nfile", "user/a.bin", "elsewhere/a.bin")) {
            val w = World(); val (a, b) = w.two()
            val s = b.play(); b.sync(); a.sync()
            // Someone edits the PC: a new current save whose description names a path that must not be written.
            val body = "payload".toByteArray()
            val files = if (bad == "user/a.bin") listOf(SaveFile("user/a.bin", 7, Hashes.sha(body)), SaveFile("user/A.BIN", 7, Hashes.sha(body))) else listOf(SaveFile(bad, 7, Hashes.sha(body)))
            val forged = runCatching { Snapshot("test.plain", files) }.getOrNull()
            val text = "tandem-save 1\nkind test.plain\ndevice aaaaaaaa Mallory\ntime 5\n" + files.sortedBy { it.path }.joinToString("") { "file ${it.sha} ${it.size} ${it.path}\n" }
            val hash = forged?.hash ?: Hashes.sha(text)
            val head = RemoteSaves(w.pc.calm(), "game-one/shared", "00000000") { "x" }.view().heads.single()
            val claimBody = Claim.body("aaaaaaaa", hash, listOf(head.id), "n")
            val claim = Claim(head.order + 1, Claim.id(claimBody), "aaaaaaaa", hash, listOf(head.id))
            w.pc.put("game-one/shared/saves/${claim.folder}/manifest", text.toByteArray())
            files.indices.forEach { w.pc.put("game-one/shared/saves/${claim.folder}/$it", body) }
            w.pc.put("game-one/shared/claims/${claim.name}", claimBody.toByteArray())
            val disk = a.disk.copy()
            val out = a.sync()
            assertTrue("$bad: $out", out == Outcome.Unavailable(Outcome.Why.VersionMissing) || out is Outcome.KeptForThisDevice)
            assertEquals("$bad: the save here is untouched", s, a.live())
            assertEquals("$bad: nothing was written outside", disk.keys.filter { !it.startsWith("tandem/") }, a.disk.drive.keys.filter { !it.startsWith("tandem/") })
        }
    }

    @Test fun unsafeNamesHereAreNotSentAnywhere() {
        val w = World(); val (a, _) = w.two()
        a.play()
        a.disk.put("emu/save/${a.account}/0100/MAIN.BIN", ByteArray(3) { 1 })
        assertEquals(Outcome.Refused(Refusal.UnsafeNames), a.sync())
        assertEquals(listOf(SaveEngine.MARKER), w.pc.drive.keys.toList())
    }

    @Test fun aDriveThatIsGoneIsNotAPcWithoutSaves() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val s2 = a.play()
        val mem = a.disk.bytes("tandem/saves/game-one/memory")!!.toList()
        // The folder answers, empty: the drive behind it is unplugged.
        w.pc.blank = true
        assertEquals(Outcome.Unavailable(Outcome.Why.NoMarker), a.sync())
        assertEquals(Outcome.Unavailable(Outcome.Why.NoMarker), b.sync())
        assertTrue("nothing was written beside the drive", w.pc.beside.isEmpty())
        assertEquals(mem, a.disk.bytes("tandem/saves/game-one/memory")!!.toList())
        assertEquals(s1, b.live())
        // It vanishes in the middle of an upload, at every call in turn: no claim is ever written beside the drive.
        w.pc.blank = false
        val start = w.pc.calls
        val probe = World(); val (pa, pb) = probe.two(); pa.play(); pa.sync(); pb.sync(); pa.play(); val p0 = probe.pc.calls; pa.sync()
        for (at in 1..(probe.pc.calls - p0)) {
            val w3 = World(); val (x, y) = w3.two(); x.play(); x.sync(); y.sync(); val sx = x.play()
            val from = w3.pc.calls
            w3.pc.during = { n -> if (n == from + at) w3.pc.blank = true }
            val out = x.sync()
            w3.pc.during = null
            // Unplugged between the last look at the marker and the claim's own write, the claim lands beside the drive:
            // then the run must not believe it.
            val beside = w3.pc.beside.keys.any { "/claims/" in it }
            w3.pc.blank = false
            assertTrue("at $at: $out", out is Outcome.Unavailable || (out is Outcome.Uploaded && !beside))
            assertEquals("at $at nothing is remembered of a claim beside the drive", beside, beside && sx !in w3.onPc())
            val after = x.sync()
            assertTrue("at $at then: $after", after == Outcome.Uploaded(sx) || after == Outcome.Same(sx))
            assertEquals(Outcome.Downloaded(sx, y.live()), y.sync())
        }
        assertTrue(start <= w.pc.calls)
        // Another folder with another marker is not this player's saves.
        w.pc.put(SaveEngine.MARKER, "tandem-saves 1\nid ${"f".repeat(32)}\n".toByteArray())
        assertEquals(Outcome.Unavailable(Outcome.Why.OtherMarker), a.sync())
        assertEquals(s2, a.live())
        // A device that was never set up does nothing at all.
        w.pc.put(SaveEngine.MARKER, "tandem-saves 1\nid ${w.marker}\n".toByteArray())
        a.marker = null
        assertEquals(Outcome.Unavailable(Outcome.Why.NoMarker), a.sync())
    }

    @Test fun setUpNeverReplacesAMarkerOrAdoptsAFolderWithFiles() {
        val s = FakeStore()
        assertNull(SaveEngine.marker(s))
        assertEquals(SetUp.Created("a".repeat(32)), SaveEngine.setUp(s, "a".repeat(32)))
        assertEquals(SetUp.Existing("a".repeat(32)), SaveEngine.setUp(s, "b".repeat(32)))
        assertEquals("a".repeat(32), SaveEngine.marker(s))
        val t = FakeStore(); t.put("game-one/shared/claims/x", ByteArray(1))
        assertEquals(SetUp.NotEmpty, SaveEngine.setUp(t, "a".repeat(32)))
        assertNull(SaveEngine.marker(t))
        // A marker cut short is no marker.
        val u = FakeStore(); u.put(SaveEngine.MARKER, "tandem-saves 1\nid aaaa".toByteArray())
        assertNull(SaveEngine.marker(u))
    }

    @Test fun historyGoneFromThePcAsksBeforePublishingAgain() {
        val w = World(); val (a, _) = w.two()
        val s = a.play(); a.sync()
        w.pc.drive.keys.filter { it.startsWith("game-one/") }.forEach { w.pc.drive.remove(it) }
        val q = a.sync() as Outcome.HistoryMissing
        assertEquals(listOf(SaveEngine.MARKER), w.pc.drive.keys.toList())
        assertEquals(q, a.sync(Answer.PublishAgain("something else")))
        assertEquals(Outcome.Uploaded(s), a.sync(Answer.PublishAgain(q.id)))
    }

    @Test fun anOlderCopyOfThePcNeverReplacesANewerSaveUnasked() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val old = w.pc.copy()
        val s2 = a.play(); a.sync(); assertEquals(Outcome.Downloaded(s2, s1), b.sync())
        // The PC's drive is put back as it was before the second save.
        w.pc.restore(old)
        val qa = a.sync(); val qb = b.sync()
        assertTrue("$qa", qa is Outcome.Conflict); assertTrue("$qb", qb is Outcome.Conflict)
        assertEquals(s2, a.live()); assertEquals(s2, b.live())
        assertEquals(Outcome.Uploaded(s2), a.sync(Answer.KeepMine((qa as Outcome.Conflict).id)))
        assertEquals(Outcome.Same(s2), b.sync())
        assertTrue(s1 in w.onPc())
    }

    @Test fun aSaveNamedButNotWholeIsUnavailableAndTouchesNothing() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        a.play(); a.sync()
        val head = RemoteSaves(w.pc.calm(), "game-one/shared", "00000000") { "x" }.view().heads.single()
        val file = "game-one/shared/saves/${head.folder}/0"
        val whole = w.pc.bytes(file)!!
        for (broken in listOf(whole.copyOf(whole.size / 2), null, whole.copyOf().also { it[5] = (it[5] + 1).toByte() })) {
            if (broken == null) w.pc.drive.remove(file) else w.pc.put(file, broken)
            val claims = w.pc.drive.keys.filter { "/claims/" in it }
            assertEquals(Outcome.Unavailable(Outcome.Why.VersionMissing), b.sync())
            assertEquals(s1, b.live())
            assertEquals("nothing pruned or claimed", claims, w.pc.drive.keys.filter { "/claims/" in it })
        }
        w.pc.put(file, whole)
        assertTrue(b.sync() is Outcome.Downloaded)
    }

    @Test fun anEarlierSaveComesBackAndTheCurrentOneIsKeptFirst() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val s2 = a.play(); a.sync(); b.sync()
        assertEquals(listOf(s1), a.history().map { it.hash })
        assertTrue(a.history().single().onPc); assertEquals("Thor", a.history().single().device)
        // The player played on and didn't sync: that save is kept before the earlier one comes back.
        val s3 = a.play()
        assertEquals(Outcome.Downloaded(s1, s3), a.restore(s1))
        assertEquals(s1, a.live())
        assertTrue(s3 in a.backups()); assertTrue(w.onPc().containsAll(listOf(s1, s2, s3)))
        assertEquals(Outcome.Same(s1), a.sync())
        assertEquals("the save brought back is the current one for the other device too", Outcome.Downloaded(s1, s2), b.sync())
        assertEquals(setOf(s2, s3), a.history().map { it.hash }.toSet())
        // One only this device still has: the PC is put back to a copy from before it.
        val old = w.pc.copy()
        val s4 = b.play(); b.sync(); a.sync()
        val s5 = b.play(); b.sync(); a.sync()
        w.pc.restore(old)
        val here = a.history().first { it.hash == s4 }
        assertFalse(here.onPc)
        val q = a.sync() as Outcome.Conflict
        assertEquals(Outcome.Uploaded(s5), a.sync(Answer.KeepMine(q.id)))
        assertEquals(Outcome.Downloaded(s4, s5), a.engine.restore(a.game, here.id))
        assertEquals(s4, a.live()); assertTrue(s5 in a.backups()); assertTrue(s5 in w.onPc())
        assertEquals(Outcome.Same(s4), a.sync())
        // Something that isn't there changes nothing.
        assertEquals(Outcome.Unavailable(Outcome.Why.VersionMissing), a.engine.restore(a.game, "0000000000000000"))
        assertEquals(Outcome.Unavailable(Outcome.Why.VersionMissing), a.engine.restore(a.game, "here-" + "0".repeat(64)))
        assertEquals(s4, a.live())
        // Without the PC nothing is brought back, and the list still shows what this device has.
        w.pc.blank = true
        assertEquals(Outcome.Unavailable(Outcome.Why.NoMarker), a.engine.restore(a.game, "here-$s5"))
        assertTrue(a.history().all { !it.onPc }); assertTrue(a.history().any { it.hash == s5 })
    }

    @Test fun theSaveNotChosenIsNotTheFirstToBePruned() {
        // The PC already keeps as many saves as it will. A device that knows none of them brings its own.
        val w = World(keep = 4); val (a, b) = w.two()
        repeat(6) { a.play(); a.sync() }
        val own = b.play()
        val q = b.sync() as Outcome.Conflict
        assertTrue(b.sync(Answer.KeepOther(q.id, q.others[0].claim!!)) is Outcome.Downloaded)
        assertTrue("kept on the PC, not pruned in the same breath", own in w.onPc())
        assertTrue(own in b.backups())
        assertEquals(Outcome.Same(a.live()!!), a.sync())
    }

    @Test fun anOlderCopyOfTheDrivePutBackTwiceNeverTakesASave() {
        val w = World(keep = 4); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val first = w.pc.copy()
        val s2 = b.play(); b.sync(); a.sync()
        val second = w.pc.copy()
        val s3 = a.play(); a.sync(); b.sync()
        val s4 = b.play(); b.sync()
        // The drive goes back a step, and then another. The PC now says s1 is current; a has s3, b has s4.
        w.pc.restore(second); w.pc.restore(first)
        val qa = a.sync()
        assertTrue("an older PC is a question, not news: $qa", qa is Outcome.Conflict)
        assertEquals(s3, a.live())
        val qb = b.sync() as Outcome.Conflict
        assertEquals(s4, b.live())
        // b takes the PC's older save on purpose. Its own is on the PC whole first, and stays there.
        assertEquals(Outcome.Downloaded(s1, s4), b.sync(Answer.KeepOther(qb.id, qb.others[0].claim!!)))
        assertTrue(s4 in w.onPc()); assertTrue(s4 in b.backups())
        // a still has to be asked: its save is not the PC's, whatever b did.
        val again = a.sync()
        assertTrue("$again", again is Outcome.Conflict)
        assertEquals(s3, a.live())
        assertTrue(w.readable().containsAll(listOf(s1, s3, s4)))
    }

    @Test fun aSaveAgreedOnOnceIsReadBackBeforeItIsReplaced() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        val s2 = a.play(); a.sync()
        // The PC still lists s1, but a file of it is gone. b remembers agreeing on s1; that is not proof.
        val folder = w.pc.drive.keys.filter { it.startsWith("game-one/shared/saves/") && it.endsWith("/claim") }.map { it.removeSuffix("/claim") }
            .first { f -> RemoteSaves(w.pc.calm(), "game-one/shared", "00000000") { "x" }.view().claims.any { it.hash == s1 && f.endsWith(it.folder) } }
        w.pc.drive.remove("$folder/0")
        assertFalse(s1 in w.onPc())
        assertEquals(Outcome.Downloaded(s2, s1), b.sync())
        assertEquals(s2, b.live())
        assertTrue("sent again before it was replaced", s1 in w.onPc())
        assertTrue(s1 in b.backups())
        assertEquals("and nobody is asked anything for it", Outcome.Same(s2), a.sync())
        assertEquals(Outcome.Same(s2), b.sync())
    }

    @Test fun aPcPutBackToAnOlderCopyWithAFullHistoryLetsNoReplacedSaveGo() {
        val w = World(); val (a, b) = w.two()
        repeat(22) { a.play(); a.sync() }
        b.sync()
        val older = w.pc.copy()
        assertEquals(20, w.pc.drive.keys.count { it.startsWith("game-one/shared/claims/") })
        // Ordinary use: b takes each new save, and its replaced saves don't pile up past twenty.
        repeat(24) { a.play(); a.sync(); assertTrue(b.sync() is Outcome.Downloaded) }
        assertEquals(20, b.backups().size)
        val kept = b.backups()
        // The drive goes back to the older copy: twenty saves, every one from before the ones b has replaced.
        w.pc.restore(older)
        val mine = b.play()
        val q = b.sync() as Outcome.Conflict
        assertTrue(b.sync(Answer.KeepOther(q.id, q.others[0].claim!!)) is Outcome.Downloaded)
        assertEquals("nothing left the device: the PC's twenty are not newer than these", (kept + mine).map { it.takeLast(6) }.toString(), b.backups().map { it.takeLast(6) }.toString())
        for (h in kept) assertTrue(h in w.readable())
        // Order numbers prove nothing: the copy's claims are renumbered above everything b knows, and still none may go.
        val names = w.pc.drive.keys.filter { it.startsWith("game-one/shared/claims/") }
        for (n in names) { val c = Claim.parse(n.substringAfterLast('/'))!!; w.pc.drive[n.substringBeforeLast('/') + "/" + c.copy(order = c.order + 500).name] = w.pc.drive.remove(n)!! }
        val more = b.play()
        val q2 = b.sync()
        if (q2 is Outcome.Conflict) b.sync(Answer.KeepOther(q2.id, q2.others[0].claim!!))
        for (h in kept + mine) assertTrue("still on the device", h in b.backups())
        check(more.isNotEmpty())
        // Once the PC really has twenty newer saves again, the old ones may go as before.
        val qa = a.sync()
        if (qa is Outcome.Conflict) a.sync(Answer.KeepMine(qa.id))
        repeat(45) { a.play(); a.sync(); b.sync() }
        assertEquals(20, b.backups().size)
    }

    @Test fun aLineCutInTheMiddleOfAReadIsThePcBeingAwayNotAnError() {
        var cut = 0
        for (at in 1..80) {
            val w = World(); val (a, b) = w.two()
            a.play(); a.sync(); b.sync()
            val s2 = a.play(); a.sync()
            w.pc.mode = FakeStore.Mode.Midway; w.pc.failAt = w.pc.calls + at
            val out = b.sync()
            if (out is Outcome.Unavailable) cut++ else assertEquals("call $at", Outcome.Downloaded(s2, b.backups().last()), out)
            w.pc.failAt = -1
            if (out is Outcome.Unavailable) assertTrue(b.sync() is Outcome.Downloaded)
            assertEquals(s2, b.live())
        }
        assertTrue("some reads were cut: $cut", cut > 5)
    }

    @Test fun aClaimCutShortOrEmptiedIsAsIfNeverWritten() {
        val w = World(); val (a, b) = w.two()
        val s1 = a.play(); a.sync(); b.sync()
        a.play(); a.sync()
        val name = w.pc.drive.keys.filter { "/claims/" in it }.maxOrNull()!!
        for (bad in listOf(ByteArray(0), w.pc.bytes(name)!!.copyOf(10))) {
            w.pc.put(name, bad)
            assertEquals(Outcome.Same(s1), b.sync())
        }
    }
}
