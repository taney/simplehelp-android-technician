package com.heartpressed.simplehelptech.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MachineGroupingTest {
    @Test
    fun slashSeparatedGroupPathBecomesNestedFolders() {
        val machines = listOf(
            RemoteMachine("SG_1", "DC01", true, os = "Windows", groups = listOf("CWDL - CWDL CPAs / Servers")),
            RemoteMachine("SG_2", "WS01", false, os = "Windows", groups = listOf("CWDL - CWDL CPAs / Workstations")),
            RemoteMachine("SG_3", "Laptop", true, os = "Windows", groups = listOf("CWDL - CWDL CPAs")),
            RemoteMachine("SG_4", "RootBox", true, os = "Linux", groups = emptyList()),
        )
        val tree = MachineTree.build(machines)
        assertEquals(1, tree.machines.size)
        assertEquals("RootBox", tree.machines[0].name)
        assertEquals(1, tree.children.size)
        val cwdl = tree.children[0]
        assertEquals("CWDL - CWDL CPAs", cwdl.name)
        assertEquals(3, cwdl.totalCount)
        assertEquals(2, cwdl.onlineCount)
        assertEquals(listOf("Laptop"), cwdl.machines.map { it.name })
        val servers = cwdl.children.first { it.name == "Servers" }
        assertEquals(1, servers.totalCount)
        assertEquals(1, servers.onlineCount)
        assertEquals("DC01", servers.machines[0].name)
        val workstations = cwdl.children.first { it.name == "Workstations" }
        assertEquals(0, workstations.onlineCount)
        assertEquals(1, workstations.totalCount)
    }

    @Test
    fun searchAndOnlineOnlyFilterKeepAggregateCountsHonest() {
        val machines = listOf(
            RemoteMachine("SG_1", "DC01", true, groups = listOf("CWDL - CWDL CPAs / Servers")),
            RemoteMachine("SG_2", "DC02", false, groups = listOf("CWDL - CWDL CPAs / Servers")),
        )
        val online = MachineTree.build(machines, onlineOnly = true)
        assertEquals(1, online.totalCount)
        assertEquals(1, online.onlineCount)
        val search = MachineTree.build(machines, query = "DC02")
        assertEquals(1, search.totalCount)
        assertTrue(search.children[0].children[0].machines[0].name == "DC02")
    }

    @Test
    fun groupPathSplitsOnSlashAndTrims() {
        assertEquals(
            listOf("CWDL - CWDL CPAs", "Servers"),
            MachineTree.groupPath(listOf("CWDL - CWDL CPAs / Servers")),
        )
        assertEquals(
            listOf("A", "B", "C"),
            MachineTree.groupPath(listOf("A", "B / C")),
        )
    }
}
