package com.heartpressed.simplehelptech.protocol

import com.heartpressed.simplehelptech.console.MachineListCache
import com.heartpressed.simplehelptech.console.MachineListStore
import com.heartpressed.simplehelptech.session.MemoryBarPreferenceStore
import com.heartpressed.simplehelptech.session.SessionToolbarItem
import com.heartpressed.simplehelptech.session.SessionToolbarPreferences
import com.heartpressed.simplehelptech.session.SessionToolbarStore
import com.heartpressed.simplehelptech.session.ShortcutBarPreferences
import com.heartpressed.simplehelptech.session.ShortcutBarStore
import com.heartpressed.simplehelptech.session.ShortcutItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class V113ParityTest {
    @Test
    fun parsesLanAdaptersAndSkipsLoopback() {
        val json = JsonValue.parse(
            """
            {
              "machineID":"SG_HQ",
              "name":"HQ-DC01",
              "hostname":"HQ-DC01",
              "wanIP":"203.0.113.10",
              "ipAddresses":[
                {"ip":"192.168.10.21","name":"Ethernet"},
                {"ip":"10.0.0.8","name":"Wi-Fi"},
                {"ip":"127.0.0.1","name":"Loopback"}
              ]
            }
            """.trimIndent(),
        )
        val machine = RemoteMachine.parse(json)!!
        assertEquals("203.0.113.10", machine.wanIP)
        assertEquals(listOf("192.168.10.21", "10.0.0.8"), machine.lanIPs)
        assertEquals("192.168.10.21, 10.0.0.8", machine.lanIPDisplay)
    }

    @Test
    fun parsesAlternateLanFieldsAndProperties() {
        val json = JsonValue.parse(
            """
            {
              "machineID":"SG_LAB",
              "name":"Win11-Workstation",
              "lanIP":"192.168.50.14",
              "localIP":"192.168.50.14",
              "internalIP":"172.16.4.9",
              "networkAdapters":[{"address":"172.16.4.9"}],
              "properties":[{"key":"LAN IP","value":"192.168.50.20, 192.168.50.21"}]
            }
            """.trimIndent(),
        )
        assertEquals(
            listOf("172.16.4.9", "192.168.50.14", "192.168.50.20", "192.168.50.21"),
            MachineNetworkInfo.lanIPs(json),
        )
        assertEquals(
            listOf("10.10.10.4"),
            MachineNetworkInfo.lanIPs(listOf(MachineProperty("Site", "Demo Lab"), MachineProperty("Local IP", "10.10.10.4"))),
        )
        assertEquals(
            listOf("192.168.10.21", "10.0.0.8"),
            MachineNetworkInfo.merging(listOf("192.168.10.21"), listOf("192.168.10.21", "10.0.0.8")),
        )
    }

    @Test
    fun parsesDiskVolumesAndUsageBars() {
        val json = JsonValue.parse(
            """
            {
              "volumes":[
                {"name":"C:","totalBytes":107374182400,"usedBytes":53687091200},
                {"drive":"D:","size":"256 GB","free":"64 GB"}
              ],
              "properties":[{"key":"Data Disk","value":"80%"}]
            }
            """.trimIndent(),
        )
        val volumes = MachineDiskInfo.volumes(json)
        assertEquals(listOf("C:", "D:", "Data Disk"), volumes.map { it.name })
        assertEquals(50.0, volumes[0].resolvedUsedPercent!!, 0.01)
        assertEquals("50 GB / 100 GB free", volumes[0].summary)
        assertTrue(volumes[1].resolvedUsedPercent!! > 70)
        assertEquals(80.0, volumes[2].resolvedUsedPercent!!, 0.01)
        assertEquals(1_073_741_824L, MachineDiskInfo.parseBytes("1 GB"))
        assertEquals("1.0 TB", MachineDiskInfo.formatBytes(1_099_511_627_776L))
    }

    @Test
    fun hiddenTelemetryDoesNotFlushVisibleRows() {
        val store = MachineListStore()
        val original = machine("SG_HQ", "HQ-DC01", wanIP = "203.0.113.10")
        store.replaceAll(listOf(original))
        assertTrue(store.flushVisible(now = 10_000, force = true))
        assertEquals(1, store.uiFlushCount)

        store.ingest(original.copy(wanIP = "203.0.113.44", lanIPs = listOf("10.0.0.8")))
        assertEquals("203.0.113.44", store.liveMachine("SG_HQ")?.wanIP)
        assertEquals(listOf("10.0.0.8"), store.liveMachine("SG_HQ")?.lanIPs)
        assertFalse(store.flushVisible(now = 14_000, force = true))
        assertEquals(1, store.uiFlushCount)
        assertEquals("203.0.113.44", store.published.first().wanIP)
    }

    @Test
    fun visibleChangesCoalesceUntilScheduledFlush() {
        val store = MachineListStore()
        store.replaceAll(listOf(machine("SG_B", "beta"), machine("SG_A", "Alpha")))
        assertTrue(store.flushVisible(now = 20_000, force = true))
        assertEquals(listOf("SG_A", "SG_B"), store.published.map { it.machineID })

        store.ingest(machine("SG_A", "Alpha").copy(online = false))
        assertFalse(store.flushVisible(now = 21_000, force = false))
        assertTrue(store.pendingVisibleFlush)
        assertTrue(store.published.first().online)

        assertTrue(store.flushVisible(now = 23_000, force = false))
        assertFalse(store.published.first().online)
        assertEquals(2, store.uiFlushCount)
    }

    @Test
    fun scrollPauseDefersVisibleFlushUntilScrollingEnds() {
        val store = MachineListStore()
        store.replaceAll(listOf(machine("SG_HQ", "HQ-DC01")))
        assertTrue(store.flushVisible(now = 30_000, force = true))

        store.setScrolling(true)
        store.ingest(machine("SG_HQ", "HQ-DC01").copy(online = false))
        assertFalse(store.flushVisible(now = 34_000, force = false))
        assertTrue(store.published.first().online)

        store.setScrolling(false)
        assertTrue(store.flushAfterScroll(now = 35_000))
        assertFalse(store.published.first().online)
    }

    @Test
    fun liveMachineReturnsFreshestRecordImmediately() {
        val store = MachineListStore()
        store.replaceAll(listOf(machine("SG_HQ", "HQ-DC01", wanIP = "203.0.113.10")))
        store.flushVisible(force = true)
        store.ingest(machine("SG_HQ", "HQ-DC01", wanIP = "198.51.100.9").copy(consoleUser = "tech.live"))
        assertEquals("198.51.100.9", store.liveMachine("SG_HQ")?.wanIP)
        assertEquals("tech.live", store.liveMachine("SG_HQ")?.consoleUser)
        assertEquals("203.0.113.10", store.published.first().wanIP)
    }

    @Test
    fun machineCacheSavesAndRestoresPerServer() {
        val directory = File.createTempFile("machines", "dir")
        directory.delete()
        directory.mkdirs()
        try {
            MachineListCache.save(
                listOf(machine("SG_HQ", "HQ-DC01"), machine("SG_FS", "File-Server")),
                "https://one.example",
                directory,
            )
            MachineListCache.save(
                listOf(machine("SG_NW", "Build-Server")),
                "https://two.example/",
                directory,
            )
            assertEquals(listOf("SG_FS", "SG_HQ"), MachineListCache.load("https://ONE.example", directory).map { it.machineID })
            assertEquals(listOf("SG_NW"), MachineListCache.load("https://two.example/", directory).map { it.machineID })
            assertTrue(MachineListCache.load("https://missing.example", directory).isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun topToolbarAndBottomButtonsPersistIndependently() {
        val store = MemoryBarPreferenceStore()
        var shortcuts = ShortcutBarStore.load(store)
        shortcuts = shortcuts.toggleHidden(ShortcutItem.F12).move(0, 3)
        ShortcutBarStore.save(shortcuts, store)

        var toolbar = SessionToolbarStore.load(store)
        assertEquals(SessionToolbarItem.entries.toList(), toolbar.order)
        assertTrue(toolbar.hidden.isEmpty())
        toolbar = toolbar.toggleHidden(SessionToolbarItem.CAD).toggleHidden(SessionToolbarItem.MENU).move(0, 4)
        SessionToolbarStore.save(toolbar, store)

        val reloadedShortcuts = ShortcutBarStore.load(store)
        val reloadedToolbar = SessionToolbarStore.load(store)
        assertTrue(ShortcutItem.F12 in reloadedShortcuts.hidden)
        assertEquals(ShortcutItem.ESCAPE, reloadedShortcuts.order[2])
        assertFalse(ShortcutItem.CAD in reloadedShortcuts.hidden)
        assertTrue(SessionToolbarItem.CAD in reloadedToolbar.hidden)
        assertTrue(SessionToolbarItem.MENU in reloadedToolbar.hidden)
        assertFalse(reloadedToolbar.visibleItems.contains(SessionToolbarItem.CAD))
        assertEquals(SessionToolbarItem.INPUT_MODE, reloadedToolbar.order[3])

        SessionToolbarStore.save(SessionToolbarPreferences.default, store)
        assertEquals(SessionToolbarPreferences.default, SessionToolbarStore.load(store))
        assertTrue(ShortcutItem.F12 in ShortcutBarStore.load(store).hidden)

        ShortcutBarStore.save(ShortcutBarPreferences.default, store)
        assertEquals(ShortcutItem.entries.toList(), ShortcutBarStore.load(store).order)
        assertEquals(SessionToolbarPreferences.default, SessionToolbarStore.load(store))
    }

    @Test
    fun existingShortcutCustomizationDoesNotCreateToolbarKeys() {
        val store = MemoryBarPreferenceStore()
        store.putStringList(ShortcutBarStore.ORDER_KEY, listOf("cad", "escape", "tab"))
        store.putStringList(ShortcutBarStore.HIDDEN_KEY, listOf("f12"))
        store.putStringList(ShortcutBarStore.COLLAPSED_KEY, listOf("true"))

        val shortcuts = ShortcutBarStore.load(store)
        assertEquals(ShortcutItem.CAD, shortcuts.order.first())
        assertTrue(ShortcutItem.F12 in shortcuts.hidden)
        assertTrue(shortcuts.collapsed)
        assertEquals(ShortcutItem.entries.size, shortcuts.order.size)
        assertEquals(SessionToolbarPreferences.default, SessionToolbarStore.load(store))
        assertFalse(store.contains(SessionToolbarStore.ORDER_KEY))
    }

    @Test
    fun restartCommandMatchesWebTechReboot() {
        assertEquals(SHMsg.commandReboot, RemoteRestart.commandType)
        assertEquals(-1061158879, RemoteRestart.command()["type"])
        assertEquals("shutdown /r /t 0\r", RemoteRestart.terminalCommand(RemoteOSKind.WINDOWS))
        assertEquals("sudo shutdown -r now\n", RemoteRestart.terminalCommand(RemoteOSKind.MAC))
        assertTrue(RemoteRestart.confirmationMessage("HQ-DC01").contains("COMMAND_REBOOT"))
        assertTrue(RemoteRestart.confirmationMessage("HQ-DC01").contains("HQ-DC01"))
    }

    private fun machine(id: String, name: String, wanIP: String = ""): RemoteMachine = RemoteMachine(
        machineID = id,
        name = name,
        online = true,
        os = "Windows 11",
        consoleUser = "demo.user",
        groups = listOf("Demo Lab"),
        hostname = name,
        wanIP = wanIP,
    )
}
