#!/usr/bin/env python3
"""Turns a sound that is already cut to repeat into an MP3 that repeats without a hiccup.

    python3 make-loop.py loop.ogg act1-name.mp3

Needs ffmpeg. An MP3 always has some filler at both ends, and a note inside that says how much to
skip. Phones and players don't agree on it: some skip 529 samples (11 ms) more than others. With
the usual silent filler that makes a small gap at every repeat. Here the filler is the loop itself,
wrapped around, so it repeats cleanly wherever a player starts, as long as it plays the right length.
"""
import struct
import subprocess
import sys

RATE = 48000
FRAME = 1152  # samples in one MP3 frame
ENCODER_DELAY = 576
DECODER_DELAY = 529
BEFORE = ENCODER_DELAY + DECODER_DELAY  # samples of the loop's end to put in front
AFTER = 576  # samples of the loop's start to put behind


def ffmpeg(*args, data=None):
    return subprocess.run(["ffmpeg", "-v", "error", *args], input=data, stdout=subprocess.PIPE, check=True).stdout


def make_loop(source, target):
    pcm = ["-f", "f32le", "-ar", str(RATE), "-ac", "2"]
    loop = ffmpeg("-i", source, "-map", "0:a", *pcm, "-")
    size = 8  # bytes per stereo sample
    length = len(loop) // size
    wrapped = loop[-BEFORE * size:] + loop + loop[:AFTER * size]
    ffmpeg("-y", *pcm, "-i", "-", "-map_metadata", "-1", "-id3v2_version", "0", "-write_id3v1", "0",
           "-c:a", "libmp3lame", "-q:a", "0", target, data=wrapped)

    # Correct the note: how many samples to skip at the start and at the end.
    mp3 = bytearray(open(target, "rb").read())
    note = max(mp3.find(b"Xing", 0, 200), mp3.find(b"Info", 0, 200))
    frames = struct.unpack(">I", mp3[note + 8:note + 12])[0]
    start = BEFORE + ENCODER_DELAY - DECODER_DELAY
    end = frames * FRAME - length - start
    assert note > 0 and 2 * DECODER_DELAY <= end < 4096, (note, end)
    mp3[note + 141:note + 144] = (start << 12 | end).to_bytes(3, "big")
    open(target, "wb").write(mp3)


if __name__ == "__main__":
    make_loop(*sys.argv[1:])
