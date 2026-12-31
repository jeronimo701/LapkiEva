package ru.govorun.keyboard.ui

fun main() {
    var count = 0
    fun verify(condition:Boolean) { check(condition); count++ }
    for (density in listOf(1f,1.5f,2f,3f)) for (rows in 4..5) {
        for (w in listOf(320,360,480,600,800,1200)) for (h in listOf(260,360,640,960)) {
            val area = FloatingBox(12, 16, (w*density).toInt(), (h*density).toInt())
            val model = FloatingKeyGeometry(area,density,(46*density).toInt(),rows)
            val b = model.restore(FloatingPlacement())
            fun fits(box:FloatingBox) = box.left >= area.left && box.top >= area.top && box.right <= area.right && box.bottom <= area.bottom && box.width > 0 && box.height > 0
            verify(fits(b))
            for (edge in FloatingEdge.entries) for (dx in listOf(-300,-50,0,50,300)) for (dy in listOf(-300,-50,0,50,300)) {
                val next = model.drag(b,edge,dx,dy)
                verify(fits(next))
                if (edge == FloatingEdge.MOVE) verify(next.width==b.width && next.height==b.height)
                else if (edge == FloatingEdge.TOP_LEFT) verify(next.right==b.right && next.bottom==b.bottom)
                else if (edge == FloatingEdge.TOP_RIGHT) verify(next.left==b.left && next.bottom==b.bottom)
                else if (edge == FloatingEdge.BOTTOM_LEFT) verify(next.right==b.right && next.top==b.top)
                else verify(next.left==b.left && next.top==b.top)
                val restored = model.restore(model.save(next,FloatingPlacement()))
                verify(kotlin.math.abs(restored.left-next.left)<=1 && kotlin.math.abs(restored.top-next.top)<=1 && kotlin.math.abs(restored.width-next.width)<=1 && kotlin.math.abs(restored.height-next.height)<=1)
            }
        }
    }
    println("PASS floating geometry: $count assertions; pure geometry, not Android rendering")
}
