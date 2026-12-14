package com.google.ai.edge.gallery.ui.home

/** Main-thread admission plus a volatile check for Gallery's model initializer. */
object GgufPilotGate {
  @Volatile var active: Boolean = false
    private set

  @Synchronized fun acquire(): Boolean {
    if (active) return false
    active = true
    return true
  }

  @Synchronized fun release() { active = false }
}
