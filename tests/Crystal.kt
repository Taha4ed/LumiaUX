package com.cosmod.launcherglass.hyperos
fun main() {
    fun plate(angle: Int, solid: Boolean = false) = GlassLens.pixels(
        0xffa8b0c2.toInt(), false, 13, 82, 94, 0, solid, 72, angle, 50, 0, true)
    fun IntArray.a(x: Int, y: Int) = this[y*256+x] ushr 24
    val p = plate(0)
    check(p.a(0,0)==0 && p.a(128,128) in 32..34)
    check(p.a(128,247)>p.a(128,8) && p.a(128,8)>p.a(128,128))
    check(p.a(128,247)>p.a(128,226) && p.a(128,226)>p.a(128,196))
    check(plate(180).a(127,8)==p.a(128,247))
    check(plate(0,true).a(128,128)==255)
    println("Crystal alpha, orientation and falloff OK")
}
