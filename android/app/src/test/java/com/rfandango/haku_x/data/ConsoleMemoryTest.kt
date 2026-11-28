package com.rfandango.haku_x.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ConsoleMemoryTest {
  @Test
  fun retailUnlessDebugKit() {
    assertEquals("ram=64", ConsoleMemory.arg(null))           // no override: a retail console
    assertEquals("ram=64", ConsoleMemory.arg("64"))
    assertEquals("ram=128", ConsoleMemory.arg("128"))
    assertEquals("ram=64", ConsoleMemory.arg("256"))          // only the two sizes a console has
    assertEquals("ram=64", ConsoleMemory.arg(""))
  }

  @Test
  fun choices() {
    assertEquals(listOf("64", "128"), ConsoleMemory.VALUES)
    assertEquals("memory", GameSetting.MEMORY.key)            // stored under "<game>/memory"
  }
}
