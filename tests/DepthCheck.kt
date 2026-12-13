package com.cosmod.launcherglass.hyperos
import java.awt.*
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.io.File
fun main(){
    val out=BufferedImage(840,280,BufferedImage.TYPE_INT_RGB)
    val g=out.createGraphics()
    g.paint=GradientPaint(0f,0f,Color(31,52,79),840f,130f,Color(191,166,152))
    g.fillRect(0,0,840,280)
    for(i in 0..2){
        val pixels=GlassLens.pixels(0xffb7c4e0.toInt(),false,10,79,88,28,false,72,i*45,24,0,false,86)
        check(pixels[0]==0 && pixels[128*256+128] ushr 24 in 24..31)
        check(pixels[8*256+128] ushr 24>50)
        val tile=BufferedImage(256,256,BufferedImage.TYPE_INT_ARGB)
        tile.setRGB(0,0,256,256,pixels,0,256)
        g.drawImage(tile,i*280+12,12,null)
    }
    g.dispose()
    ImageIO.write(out,"png",File("outputs/Cam-kenarlari.png"))
}
