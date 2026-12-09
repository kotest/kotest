package io.kotest.common

/**
 * 64-bit FNV-1a over the UTF-16 code units of [value].
 *
 * Used to derive seeds from names, instead of [String.hashCode], so a derived seed is defined by
 * this code rather than by each platform's string hashing, and so it uses 64 bits rather than 32.
 */
@KotestInternal
fun fnv1a64(value: String): Long {
   var hash = -0x340d631b7bdddcdbL // 0xcbf29ce484222325, the FNV-1a 64-bit offset basis
   for (c in value) {
      hash = hash xor c.code.toLong()
      hash *= 0x100000001b3L // the FNV-1a 64-bit prime
   }
   return hash
}
