package com.sksamuel.hoplite.decoder

import io.kotest.core.spec.style.FunSpec
import io.kotest.matchers.shouldBe

class SizeInBytesDecoderTest : FunSpec({
  val units = listOf(
    InformationUnit.Kilobytes,
    InformationUnit.Megabytes,
    InformationUnit.Gigabytes,

    InformationUnit.Octets,
    InformationUnit.Kibibytes,
    InformationUnit.Mebibytes,
    InformationUnit.Gibibytes
  )

  test("conversion between bytes and other units") {
    val size = 8
    for (unit in units) {
      SizeInBytes((size * unit.ratioToPrimary).toLong()).convert(unit) shouldBe size
    }
  }

  // Anchors the actual definition of each unit, independent of the round-trip test
  // above (which would happily round-trip with a wrong constant in both directions).
  test("each unit has the correct ratio to one byte") {
    InformationUnit.Bytes.ratioToPrimary shouldBe 1.0
    InformationUnit.Octets.ratioToPrimary shouldBe 1.0   // 1 octet == 8 bits == 1 byte
    InformationUnit.Bits.ratioToPrimary shouldBe 0.125   // 1 bit == 1/8 byte
    InformationUnit.Kilobytes.ratioToPrimary shouldBe 1000.0
    InformationUnit.Kibibytes.ratioToPrimary shouldBe 1024.0
  }

  test("parse converts string-with-unit to byte count") {
    SizeInBytes.parse("5B")?.size shouldBe 5L
    SizeInBytes.parse("5o")?.size shouldBe 5L  // previously yielded 0 because octets had ratio 1/8
    SizeInBytes.parse("8bit")?.size shouldBe 1L
    SizeInBytes.parse("2KB")?.size shouldBe 2000L
    SizeInBytes.parse("2KiB")?.size shouldBe 2048L
  }

  test("octets() returns the same count as bytes() since 1 octet == 1 byte") {
    val size = SizeInBytes(64)
    size.octets() shouldBe size.bytes()
  }

  test("converting large byte counts does not round to the next unit") {
    val size = SizeInBytes(9007199254740993L)
    size.octets() shouldBe size.bytes()
    SizeInBytes(Long.MAX_VALUE).kibibytes() shouldBe Long.MAX_VALUE / 1024
    SizeInBytes(Long.MAX_VALUE).convert(InformationUnit.Zebibytes) shouldBe 0L
  }

  test("conversion to bits preserves precision and saturates on overflow") {
    SizeInBytes(9007199254740993L).convert(InformationUnit.Bits) shouldBe 72057594037927944L
    SizeInBytes(Long.MAX_VALUE).convert(InformationUnit.Bits) shouldBe Long.MAX_VALUE
    SizeInBytes(Long.MIN_VALUE).convert(InformationUnit.Bits) shouldBe Long.MIN_VALUE
  }

  test("parse keeps exact byte counts above 2^53") {
    SizeInBytes.parse("9007199254740993B")?.size shouldBe 9007199254740993L
    SizeInBytes.parse("9223372036854775807B")?.size shouldBe Long.MAX_VALUE
  }

  test("parse rejects sizes that do not fit in a Long") {
    SizeInBytes.parse("16EiB") shouldBe null
    SizeInBytes.parse("1ZB") shouldBe null
    SizeInBytes.parse("99999999999999999999B") shouldBe null
  }
})
