package io.github.mihsian77.mirrorhub

import java.math.BigInteger
import java.security.MessageDigest
import java.util.Base64

/**
 * 节点清单的 Ed25519 分离签名校验（RFC 8032）。
 *
 * 公钥对应 CI 的 DATA_SIGNING_KEY；私钥只在 GitHub Secrets，不进入仓库或安装包。
 * 校验对象是原始 JSON 字节，签名文件内容是 64 字节签名的 Base64 文本。
 */
object NodeSignature {

    /** 32 字节 Ed25519 公钥（Raw）的 Base64；与 platforms/github/platform.json 的数据签名公钥保持一致。 */
    const val PUBLIC_KEY_B64 = "AZa3BeVVwumqkH5UztaF26bBNubH02t4SBAdMef3HYg="

    private val P = BigInteger.ONE.shiftLeft(255).subtract(BigInteger.valueOf(19))
    private val L = BigInteger.ONE.shiftLeft(252)
        .add(BigInteger("27742317777372353535851937790883648493"))
    private val D = BigInteger.valueOf(-121665)
        .multiply(BigInteger.valueOf(121666).modInverse(P))
        .mod(P)
    private val SQRT_M1 = BigInteger.valueOf(2).modPow(P.subtract(BigInteger.ONE).shiftRight(2), P)
    private val BASE = Point(
        x = BigInteger("15112221349535400772501151409588531511454012693041857206046113283949847762202"),
        y = BigInteger("46316835694926478169428394003475163141307993866256225615783033603165251855960"),
        z = BigInteger.ONE,
        t = BigInteger("0"),
    ).let { p ->
        Point(p.x, p.y, p.z, p.x.multiply(p.y).mod(P))
    }
    private val IDENTITY = Point(BigInteger.ZERO, BigInteger.ONE, BigInteger.ONE, BigInteger.ZERO)

    /** 校验 UTF-8 文本的签名；任何解码或验签异常都按失败处理。 */
    fun verify(payload: String, signatureBase64: String?, publicKeyBase64: String = PUBLIC_KEY_B64): Boolean {
        if (signatureBase64.isNullOrBlank()) return false
        return verify(payload.toByteArray(Charsets.UTF_8), signatureBase64, publicKeyBase64)
    }

    /** 校验原始 JSON 字节的签名；任何解码或验签异常都按失败处理。 */
    fun verify(payload: ByteArray, signatureBase64: String?, publicKeyBase64: String = PUBLIC_KEY_B64): Boolean {
        if (signatureBase64.isNullOrBlank()) return false
        return try {
            val signature = Base64.getDecoder().decode(signatureBase64.trim())
            val publicKey = Base64.getDecoder().decode(publicKeyBase64.trim())
            verifyRaw(payload, signature, publicKey)
        } catch (_: Exception) {
            false
        }
    }

    private fun verifyRaw(payload: ByteArray, signature: ByteArray, publicKey: ByteArray): Boolean {
        if (signature.size != 64 || publicKey.size != 32) return false
        val rBytes = signature.copyOfRange(0, 32)
        val s = littleEndian(signature.copyOfRange(32, 64))
        if (s >= L) return false
        val a = decodePoint(publicKey) ?: return false

        val digest = MessageDigest.getInstance("SHA-512").digest(rBytes + publicKey + payload)
        val k = littleEndian(digest).mod(L)

        val sb = scalarMult(s, BASE)
        val negA = Point(mod(-a.x), a.y, a.z, mod(-a.t))
        val ka = scalarMult(k, negA)
        return encodePoint(add(sb, ka)).contentEquals(rBytes)
    }

    private data class Point(val x: BigInteger, val y: BigInteger, val z: BigInteger, val t: BigInteger)

    private fun mod(value: BigInteger): BigInteger = value.mod(P)

    private fun add(a: Point, b: Point): Point {
        val x1 = a.x
        val y1 = a.y
        val z1 = a.z
        val t1 = a.t
        val x2 = b.x
        val y2 = b.y
        val z2 = b.z
        val t2 = b.t
        val aa = mod((y1.subtract(x1)).multiply(y2.subtract(x2)))
        val bb = mod((y1.add(x1)).multiply(y2.add(x2)))
        val cc = mod(t1.multiply(BigInteger.valueOf(2)).multiply(D).multiply(t2))
        val dd = mod(z1.multiply(BigInteger.valueOf(2)).multiply(z2))
        val e = mod(bb.subtract(aa))
        val f = mod(dd.subtract(cc))
        val g = mod(dd.add(cc))
        val h = mod(bb.add(aa))
        return Point(
            x = mod(e.multiply(f)),
            y = mod(g.multiply(h)),
            z = mod(f.multiply(g)),
            t = mod(e.multiply(h)),
        )
    }

    private fun doublePoint(p: Point): Point {
        val a = mod(p.x.multiply(p.x))
        val b = mod(p.y.multiply(p.y))
        val c = mod(p.z.multiply(p.z).multiply(BigInteger.valueOf(2)))
        val d = mod(a.negate())
        val xy = p.x.add(p.y)
        val e = mod(xy.multiply(xy).subtract(a).subtract(b))
        val g = mod(d.add(b))
        val f = mod(g.subtract(c))
        val h = mod(d.subtract(b))
        return Point(
            x = mod(e.multiply(f)),
            y = mod(g.multiply(h)),
            z = mod(f.multiply(g)),
            t = mod(e.multiply(h)),
        )
    }

    private fun scalarMult(scalar: BigInteger, point: Point): Point {
        var n = scalar
        var addend = point
        var result = IDENTITY
        while (n.signum() > 0) {
            if (n.testBit(0)) result = add(result, addend)
            addend = doublePoint(addend)
            n = n.shiftRight(1)
        }
        return result
    }

    private fun decodePoint(bytes: ByteArray): Point? {
        if (bytes.size != 32) return null
        val sign = (bytes[31].toInt() ushr 7) and 1
        val yBytes = bytes.copyOf()
        yBytes[31] = (yBytes[31].toInt() and 0x7f).toByte()
        val y = littleEndian(yBytes)
        if (y >= P) return null

        val y2 = mod(y.multiply(y))
        val u = mod(y2.subtract(BigInteger.ONE))
        val v = mod(D.multiply(y2).add(BigInteger.ONE))
        val x2 = mod(u.multiply(v.modInverse(P)))
        var x = mod(x2.modPow(P.add(BigInteger.valueOf(3)).shiftRight(3), P))
        if (mod(x.multiply(x).subtract(x2)) != BigInteger.ZERO) {
            x = mod(x.multiply(SQRT_M1))
        }
        if (mod(x.multiply(x).subtract(x2)) != BigInteger.ZERO) return null
        if (x == BigInteger.ZERO && sign == 1) return null
        if ((if (x.testBit(0)) 1 else 0) != sign) x = mod(P.subtract(x))
        return Point(x, y, BigInteger.ONE, mod(x.multiply(y)))
    }

    private fun encodePoint(p: Point): ByteArray {
        val zInv = p.z.modInverse(P)
        val x = mod(p.x.multiply(zInv))
        val y = mod(p.y.multiply(zInv))
        val out = ByteArray(32)
        val raw = y.toByteArray()
        for (i in 0 until 32) {
            val idx = raw.size - 1 - i
            out[i] = if (idx >= 0) raw[idx] else 0
        }
        if (x.testBit(0)) out[31] = (out[31].toInt() or 0x80).toByte()
        return out
    }

    private fun littleEndian(bytes: ByteArray): BigInteger = BigInteger(1, bytes.reversedArray())
}
