package com.choresync.household.security;

import java.security.SecureRandom;

/*
 * Random household invite codes. Kept separate from the household ID so that
 * knowing an ID (it appears in URLs and API responses) does not let anyone join.
 * 12 characters from a 32-symbol alphabet = 60 bits.
 */
public final class InviteCodes {
  private static final char[] ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray();
  private static final int LENGTH = 12;
  private static final SecureRandom RANDOM = new SecureRandom();

  private InviteCodes() {
  }

  public static String generate() {
    char[] code = new char[LENGTH];
    for (int i = 0; i < LENGTH; i++) {
      code[i] = ALPHABET[RANDOM.nextInt(ALPHABET.length)];
    }
    return new String(code);
  }
}
