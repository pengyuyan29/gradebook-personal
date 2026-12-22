package cn.gradebook.personal.data

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * 零外部依赖的纯 Kotlin 标准 QR Code 编码器（ISO/IEC 18004，Byte 模式，ECC-L，支持 Version 1–10，最多 271 字节 UTF-8），
 * 专用于渲染新教育扫码登录二维码，不引入任何第三方库。
 */
object QrCodeGenerator {
    private data class VersionSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecCodewordsPerBlock: Int,
        val numBlocksGroup1: Int,
        val dataCodewordsGroup1: Int,
        val numBlocksGroup2: Int = 0,
        val dataCodewordsGroup2: Int = 0,
        val alignmentCenters: IntArray = intArrayOf(),
    ) {
        val totalDataCodewords: Int get() = numBlocksGroup1 * dataCodewordsGroup1 + numBlocksGroup2 * dataCodewordsGroup2
        val size: Int get() = version * 4 + 17
    }

    // ECC Level L specifications for QR Versions 1..10
    private val specsL = listOf(
        VersionSpec(1, 26, 7, 1, 19, alignmentCenters = intArrayOf()),
        VersionSpec(2, 44, 10, 1, 34, alignmentCenters = intArrayOf(6, 18)),
        VersionSpec(3, 70, 15, 1, 55, alignmentCenters = intArrayOf(6, 22)),
        VersionSpec(4, 100, 20, 1, 80, alignmentCenters = intArrayOf(6, 26)),
        VersionSpec(5, 134, 26, 1, 108, alignmentCenters = intArrayOf(6, 30)),
        VersionSpec(6, 172, 18, 2, 68, alignmentCenters = intArrayOf(6, 34)),
        VersionSpec(7, 196, 20, 2, 78, alignmentCenters = intArrayOf(6, 22, 38)),
        VersionSpec(8, 242, 24, 2, 97, alignmentCenters = intArrayOf(6, 24, 42)),
        VersionSpec(9, 292, 30, 2, 116, alignmentCenters = intArrayOf(6, 26, 46)),
        VersionSpec(10, 346, 18, 2, 68, 2, 69, alignmentCenters = intArrayOf(6, 28, 50)),
    )

    private val gfExp = IntArray(512)
    private val gfLog = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            gfExp[i] = x
            gfLog[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11d
        }
        for (i in 255 until 512) gfExp[i] = gfExp[i - 255]
    }

    private fun gfMul(a: Int, b: Int): Int = if (a == 0 || b == 0) 0 else gfExp[gfLog[a] + gfLog[b]]

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(poly.size + 1)
            val factor = gfExp[i]
            for (j in poly.indices) {
                next[j] = next[j] xor poly[j]
                next[j + 1] = next[j + 1] xor gfMul(poly[j], factor)
            }
            poly = next
        }
        return poly
    }

    private fun rsRemainder(data: ByteArray, ecLen: Int): ByteArray {
        val gen = rsGeneratorPoly(ecLen)
        val res = IntArray(ecLen)
        for (b in data) {
            val factor = (b.toInt() and 0xFF) xor res[0]
            System.arraycopy(res, 1, res, 0, ecLen - 1)
            res[ecLen - 1] = 0
            for (i in 0 until ecLen) {
                res[i] = res[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return ByteArray(ecLen) { res[it].toByte() }
    }

    fun encodeMatrix(text: String): Array<BooleanArray> {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = specsL.firstOrNull { s ->
            val countBits = if (s.version <= 9) 8 else 16
            val capacityBits = s.totalDataCodewords * 8
            4 + countBits + bytes.size * 8 <= capacityBits
        } ?: throw IllegalArgumentException("二维码内容过长（${bytes.size} 字节）")

        val bits = ArrayList<Boolean>(spec.totalDataCodewords * 8)
        fun appendBits(value: Int, len: Int) {
            for (i in len - 1 downTo 0) bits.add(((value ushr i) and 1) == 1)
        }

        // Byte mode indicator (0100)
        appendBits(0b0100, 4)
        appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
        for (b in bytes) appendBits(b.toInt() and 0xFF, 8)

        val capacityBits = spec.totalDataCodewords * 8
        val terminator = minOf(4, capacityBits - bits.size)
        repeat(terminator) { bits.add(false) }
        while (bits.size % 8 != 0) bits.add(false)

        val dataCodewords = ByteArray(spec.totalDataCodewords)
        var cwIdx = 0
        var bitIdx = 0
        while (bitIdx < bits.size) {
            var v = 0
            for (k in 0 until 8) {
                v = (v shl 1) or (if (bits[bitIdx++]) 1 else 0)
            }
            dataCodewords[cwIdx++] = v.toByte()
        }
        val padBytes = byteArrayOf(0xEC.toByte(), 0x11.toByte())
        var padIdx = 0
        while (cwIdx < dataCodewords.size) {
            dataCodewords[cwIdx++] = padBytes[padIdx++ and 1]
        }

        // Split into RS blocks & compute EC
        val dataBlocks = ArrayList<ByteArray>()
        val ecBlocks = ArrayList<ByteArray>()
        var offset = 0
        repeat(spec.numBlocksGroup1) {
            val blk = dataCodewords.copyOfRange(offset, offset + spec.dataCodewordsGroup1)
            offset += spec.dataCodewordsGroup1
            dataBlocks.add(blk)
            ecBlocks.add(rsRemainder(blk, spec.ecCodewordsPerBlock))
        }
        repeat(spec.numBlocksGroup2) {
            val blk = dataCodewords.copyOfRange(offset, offset + spec.dataCodewordsGroup2)
            offset += spec.dataCodewordsGroup2
            dataBlocks.add(blk)
            ecBlocks.add(rsRemainder(blk, spec.ecCodewordsPerBlock))
        }

        val interleaved = ArrayList<Byte>(spec.totalCodewords)
        val maxDataLen = maxOf(spec.dataCodewordsGroup1, spec.dataCodewordsGroup2)
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) if (i < blk.size) interleaved.add(blk[i])
        }
        for (i in 0 until spec.ecCodewordsPerBlock) {
            for (blk in ecBlocks) interleaved.add(blk[i])
        }

        val size = spec.size
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        // Finder patterns + separators
        fun drawFinder(cr: Int, cc: Int) {
            for (dr in -4..4) {
                for (dc in -4..4) {
                    val dist = maxOf(abs(dr), abs(dc))
                    val r = cr + dr
                    val c = cc + dc
                    if (r in 0 until size && c in 0 until size) {
                        setFunc(r, c, dist != 2 && dist != 4)
                    }
                }
            }
        }
        drawFinder(3, 3)
        drawFinder(3, size - 4)
        drawFinder(size - 4, 3)

        // Timing patterns
        for (i in 8 until size - 8) {
            val dark = (i % 2 == 0)
            setFunc(6, i, dark)
            setFunc(i, 6, dark)
        }

        // Alignment patterns
        val centers = spec.alignmentCenters
        for (r in centers) {
            for (c in centers) {
                if (isFunction[r][c]) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        setFunc(r + dr, c + dc, maxOf(abs(dr), abs(dc)) != 1)
                    }
                }
            }
        }

        // Reserve format info areas & dark module
        for (i in 0..8) {
            if (!isFunction[8][i]) setFunc(8, i, false)
            if (!isFunction[i][8]) setFunc(i, 8, false)
        }
        for (i in size - 8 until size) {
            setFunc(8, i, false)
            setFunc(i, 8, false)
        }
        setFunc(size - 8, 8, true)

        // Version info for v >= 7
        if (spec.version >= 7) {
            var rem = spec.version
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val vBits = (spec.version shl 12) or rem
            for (i in 0 until 18) {
                val dark = ((vBits ushr i) and 1) == 1
                val a = size - 11 + i % 3
                val b = i / 3
                setFunc(a, b, dark)
                setFunc(b, a, dark)
            }
        }

        // Place data bits in zigzag
        var bitCursor = 0
        val totalBits = interleaved.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right--
            val upward = ((right + 1) and 2) == 0
            for (vert in 0 until size) {
                val r = if (upward) size - 1 - vert else vert
                for (j in 0..1) {
                    val c = right - j
                    if (!isFunction[r][c]) {
                        val dark = if (bitCursor < totalBits) {
                            val b = interleaved[bitCursor ushr 3].toInt() and 0xFF
                            ((b ushr (7 - (bitCursor and 7))) and 1) == 1
                        } else false
                        modules[r][c] = dark
                        bitCursor++
                    }
                }
            }
            right -= 2
        }

        // Pick lowest-penalty mask among 0..7
        var bestMask = 0
        var bestPenalty = Int.MAX_VALUE
        var bestGrid = modules
        for (mask in 0..7) {
            val grid = Array(size) { r -> BooleanArray(size) { c -> modules[r][c] } }
            for (r in 0 until size) {
                for (c in 0 until size) {
                    if (!isFunction[r][c] && maskBit(mask, r, c)) {
                        grid[r][c] = !grid[r][c]
                    }
                }
            }
            writeFormatBits(grid, mask)
            val pen = penaltyScore(grid)
            if (pen < bestPenalty) {
                bestPenalty = pen
                bestMask = mask
                bestGrid = grid
            }
        }
        writeFormatBits(bestGrid, bestMask)
        return bestGrid
    }

    private fun maskBit(mask: Int, r: Int, c: Int): Boolean = when (mask) {
        0 -> (r + c) % 2 == 0
        1 -> r % 2 == 0
        2 -> c % 3 == 0
        3 -> (r + c) % 3 == 0
        4 -> (r / 2 + c / 3) % 2 == 0
        5 -> (r * c) % 2 + (r * c) % 3 == 0
        6 -> ((r * c) % 2 + (r * c) % 3) % 2 == 0
        else -> ((r + c) % 2 + (r * c) % 3) % 2 == 0
    }

    private fun writeFormatBits(grid: Array<BooleanArray>, mask: Int) {
        val size = grid.size
        // ECC Level L format indicator = 01
        val data = (0b01 shl 3) or mask
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412

        for (i in 0..5) grid[8][i] = ((bits ushr i) and 1) == 1
        grid[8][7] = ((bits ushr 6) and 1) == 1
        grid[8][8] = ((bits ushr 7) and 1) == 1
        grid[7][8] = ((bits ushr 8) and 1) == 1
        for (i in 9..14) grid[14 - i][8] = ((bits ushr i) and 1) == 1

        for (i in 0..7) grid[size - 1 - i][8] = ((bits ushr i) and 1) == 1
        for (i in 8..14) grid[8][size - 15 + i] = ((bits ushr i) and 1) == 1
        grid[size - 8][8] = true
    }

    private fun penaltyScore(grid: Array<BooleanArray>): Int {
        val size = grid.size
        var penalty = 0
        // Adjacent modules in row/col
        for (r in 0 until size) {
            var run = 1
            for (c in 1 until size) {
                if (grid[r][c] == grid[r][c - 1]) {
                    run++
                    if (run == 5) penalty += 3 else if (run > 5) penalty += 1
                } else run = 1
            }
        }
        for (c in 0 until size) {
            var run = 1
            for (r in 1 until size) {
                if (grid[r][c] == grid[r - 1][c]) {
                    run++
                    if (run == 5) penalty += 3 else if (run > 5) penalty += 1
                } else run = 1
            }
        }
        // 2x2 blocks
        for (r in 0 until size - 1) {
            for (c in 0 until size - 1) {
                val b = grid[r][c]
                if (b == grid[r][c + 1] && b == grid[r + 1][c] && b == grid[r + 1][c + 1]) penalty += 3
            }
        }
        return penalty
    }

    fun toBitmap(text: String, pixelSize: Int = 560, quietZone: Int = 4): Bitmap {
        val matrix = encodeMatrix(text)
        val n = matrix.size
        val total = n + quietZone * 2
        val scale = maxOf(1, pixelSize / total)
        val imgSize = total * scale
        val pixels = IntArray(imgSize * imgSize) { Color.WHITE }
        for (r in 0 until n) {
            for (c in 0 until n) {
                if (matrix[r][c]) {
                    val startY = (r + quietZone) * scale
                    val startX = (c + quietZone) * scale
                    for (dy in 0 until scale) {
                        val rowOffset = (startY + dy) * imgSize + startX
                        for (dx in 0 until scale) {
                            pixels[rowOffset + dx] = Color.BLACK
                        }
                    }
                }
            }
        }
        return Bitmap.createBitmap(pixels, imgSize, imgSize, Bitmap.Config.ARGB_8888)
    }
}
