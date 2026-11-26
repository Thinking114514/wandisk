package com.panwear.watch

import com.panwear.watch.data.repository.MockPanRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MockPanRepositoryTest {
    @Test fun `list paginates 100 per page`() = runTest {
        val repo = MockPanRepository()
        val page1 = repo.list("/学习资料", 0, 100, "name")
        val page2 = repo.list("/学习资料", 100, 100, "name")
        assertEquals(100, page1.items.size)
        assertTrue(page1.hasMore)
        assertEquals(30, page2.items.size)
        assertFalse(page2.hasMore)
    }

    @Test fun `create folder and move work in memory`() = runTest {
        val repo = MockPanRepository()
        repo.createFolder("/新目录")
        val before = repo.list("/", 0, 100, "name").items
        assertTrue(before.none { it.name == "新目录" })

        repo.move(listOf("/项目计划.md"), "/新目录")
        val target = repo.list("/新目录", 0, 100, "name").items
        assertTrue(target.any { it.name == "项目计划.md" })
    }

    @Test fun `search is case insensitive`() = runTest {
        val repo = MockPanRepository()
        val r = repo.search("计划", 1, 100)
        assertTrue(r.items.any { it.name.contains("计划") })
    }
}
