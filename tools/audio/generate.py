#!/usr/bin/env python3
"""Regenerate Cursed Audio Engine cues from original synthesis, no external samples."""
from array import array
import json
from math import cos, exp, pi, sin, sqrt, tanh, tau
from pathlib import Path
import random
import re
import subprocess
import sys
import zlib

ASSETS = Path(__file__).resolve().parents[2] / "src/main/resources/assets/cursedtech"
RATE = 24000

# Carrier Hz, secondary partial, filtered-air mix, FM depth, English and Russian display labels.
PATCH = {
    "blue":        (201, 1.503, .18, .41, "Blue", "Синий"),
    "red":         (127, 2.013, .42, .65, "Red", "Красный"),
    "purple":      (108, 1.421, .21, 1.8, "Hollow Purple", "Пустотный фиолетовый"),
    "fuga":        ( 85, 2.340, .94, .46, "Fuga", "Фуга"),
    "wcs":         (398, 2.722, .66, .32, "World slash", "Разрез мира"),
    "black_flash": ( 90, 2.516, .61, 2.2, "Black Flash", "Чёрная вспышка"),
    "rika":        (246, 1.188, .20, .48, "Rika", "Рика"),
    "shikigami":   (160, 1.335, .59, .82, "Shikigami", "Сикигами"),
    "domain":      ( 78, 1.499, .18, .25, "Domain", "Территория"),
    "clash":       (248, 2.762, .54, .77, "Technique clash", "Столкновение техник"),
    "fist":        (106, 1.978, .32, .56, "Divergent fist", "Расходящийся кулак"),
    "infinity":    (414, 2.013, .04, .16, "Infinity deflects", "Бесконечность отражает удар"),
    "dismantle":   (942, 1.746, .22, .45, "Dismantle", "Расщепление"),
    "cleave":      (132, 2.316, .16, .64, "Cleave", "Рассечение"),
    "jogo":        ( 69, 1.449, .32, .81, "Volcanic eruption", "Извержение вулкана"),
    "jogo_rumble": ( 55, 1.970, .19, .45, "Magma rumbles", "Магма грохочет"),
    "ten_shadows": (174, 1.490, .10, .45, "Ten Shadows", "Десять теней"),
    "void_fast":   (681, 1.208, .11, .26, "Brief Unlimited Void", "Краткая Бесконечная пустота"),
}
# Phase duration (seconds), attenuation distance (blocks), caption suffixes.
PHASE = {
    "windup":   (.20,  24, "windup", "подготовка"),
    "charge":   (1.35, 24, "charging", "накопление энергии"),
    "release":  (.39,  32, "release", "выпуск"),
    "travel":   (1.10, 28, "in flight", "полёт"),
    "impact":   (.67,  48, "impact", "удар"),
    "cancel":   (.27,  24, "interrupted", "прерывание"),
    "recovery": (.43,  18, "fading", "затихание"),
}


def supported(profile, phase):
    if profile in ("ten_shadows", "void_fast"):
        return phase in ("windup", "release", "cancel") or profile == "ten_shadows" and phase == "impact"
    if profile == "dismantle":
        return phase in ("release", "impact")
    if profile in ("clash", "domain", "infinity", "cleave", "jogo", "jogo_rumble"):
        return phase == "impact"
    if phase == "travel":
        return profile in ("red", "purple", "fuga")
    if phase == "impact":
        return profile != "shikigami"
    if phase in ("windup", "charge", "cancel"):
        return profile != "black_flash"
    return True


def synth(profile, phase, variant):
    """Integrate instantaneous frequency, then layer resonators, air, transients and sub."""
    rng = random.Random(zlib.crc32(f"{profile}:{phase}:{variant}".encode()))
    hz, ratio, air, depth = PATCH[profile][:4]
    hz *= 1.0 if not variant else .936
    duration = PHASE[phase][0]
    if profile == "domain":
        duration = 1.76
    if profile == "black_flash" and phase == "impact":
        duration = .48
    if phase == "impact":
        duration = {"infinity": .48, "dismantle": .22, "cleave": .15, "jogo": 1.44,
                    "jogo_rumble": 1.18, "fist": .32}.get(profile, duration)
    if profile == "dismantle" and phase == "release":
        duration = .21
    if profile == "ten_shadows":
        duration = {"windup": .31, "release": .35, "cancel": .18, "impact": .22}[phase]
    elif profile == "void_fast":
        duration = {"windup": .245, "release": .26, "cancel": .16}[phase]
    n = round(duration * RATE)
    overlap = round(.095 * RATE) if phase in ("charge", "travel") else 0
    data = []
    oscillator = sub = low = rumble = 0.
    for i in range(n + overlap):
        t = i / RATE
        u = t / duration
        noise = rng.uniform(-1, 1)
        low += .24 * (noise - low)
        rumble += .035 * (noise - rumble)
        hiss = low - rumble
        swell = sin(tau * (4.1 + .6 * variant) * t)
        if phase == "charge":
            pitch, env = 1 + .04 * swell, .7 + .13 * swell
        elif phase == "travel":
            pitch, env = 1.38 + .12 * swell, .8 + .11 * sin(69 * t)
            hiss *= 1.8
        elif phase == "windup":
            pitch, env = .65 + .95 * u * u, (.25 + .75 * u) * (1 - u**9)
        elif phase == "cancel":
            pitch, env = 1.45 - 1.15 * u, (1 - u)**1.4
        elif phase == "release":
            pitch, env = .94 + 1.35 * exp(-16 * t), (1 - u)**1.6
        elif phase == "impact":
            pitch, env = .74 + 1.64 * exp(-32 * t), (1 - u)**2
        else:
            pitch, env = .83 - .25 * u, sin(pi * u)**.75 * (1 - u)
        if profile == "blue" and not overlap:
            pitch *= .6 + .9 * u
        elif profile == "wcs":
            pitch *= .7 + .27 * sin(8 * t)
            hiss += .38 * (noise - low)
        elif profile == "shikigami":
            env *= .74 + .26 * sin(65 * t)
        elif profile == "rika":
            pitch *= 1 + .026 * sin(36 * t) + .09 * sin(6 * t)
        elif profile == "infinity":
            pitch = 1. + .17 * exp(-38 * t)
        elif profile == "dismantle":
            pitch = (1.65 - 1.13 * u) if phase == "release" else (.54 + .91 * exp(-31 * t))
        elif profile == "ten_shadows":
            pitch = 1.0 + .73 * u if phase == "windup" else .70 + .98 * exp(-16 * t)
        elif profile == "void_fast":
            pitch = .66 + .94 * u if phase == "windup" else .65 + .58 * exp(-22 * t)
        elif profile == "jogo_rumble":
            pitch = .80 + .57 * u * u + .08 * swell
        oscillator += tau * hz * pitch / RATE
        sub += tau * (49 + hz / 18 + 87 * exp(-25 * t)) / RATE
        carrier = sin(oscillator + depth * sin(oscillator * ratio))
        partial = sin(oscillator * ratio + .21 * swell)
        body = .54 * carrier + .29 * partial
        if profile == "fuga":
            body = .16 * body + 1.8 * rumble + .38 * noise * max(0, sin(31 * t))**6
        elif profile == "purple":
            body *= .77 + .31 * sin(oscillator * .493)
        elif profile in ("domain", "rika"):
            body += .31 * sin(oscillator * .994) + .24 * sin(oscillator * 2.006)
        elif profile == "clash":
            body += .40 * sin(oscillator * 4.12) * exp(-8 * t)
        # Accents have their own transients. Avoid stacking the standard explosion on every contact.
        if profile == "infinity":
            # A glass membrane rebounds, then leaves two slowly beating partials.
            body = .42 * (sin(oscillator) + sin(oscillator * 1.014))
            body += .36 * partial + (.54 * sin(oscillator * 4.23) + hiss) * exp(-34 * t)
        elif profile == "dismantle":
            # A slicing up-close hiss cuts through a descending metallic whistle.
            if phase == "release":
                env = sin(pi * u**.64)**1.6
                body = .31 * carrier + .84 * hiss + .28 * (noise - low)
            else:
                body = .37 * partial + 1.27 * (noise - low) * exp(-27 * t) + .52 * sin(sub * 2)
        elif profile == "cleave":
            # Four server contacts may be only two ticks apart: leave a very short, dry tail.
            body = .83 * carrier + 1.35 * low + (noise - low) * exp(-94 * abs(t - .016))
            body += .45 * sin(sub * 1.71) * exp(-85 * abs(t - .043))
        elif profile == "jogo_rumble":
            env = sin(pi * u)**.63 * (.28 + .72 * u)
            body = .57 * carrier + .28 * partial + 1.54 * rumble
            body += .44 * noise * max(0, sin(42 * t + 2.3 * swell))**12
        elif profile == "jogo":
            fractures = sum(exp(-46 * abs(t - strike)) for strike in (.012, .089, .23, .42, .69))
            body = .77 * sin(sub) + 1.82 * rumble + .38 * carrier
            body += (1.35 * hiss + .44 * noise + .54 * sin(sub * 2.3)) * fractures
        elif profile == "ten_shadows":
            # Summon from a hollow, wet resonance rather than volcanic percussion.
            wet = sin(oscillator * .42 + 2.4 * sin(oscillator * .73))
            body = .53 * wet + .35 * carrier + .26 * partial + .81 * rumble
            if phase == "impact":
                body += (.56 * low + .30 * noise) * exp(-68 * t)
            if phase == "release":
                body += .44 * wet * exp(-37 * abs(t - .042))
        elif profile == "void_fast":
            # A brief upward tension followed by a glass notch, not the normal long domain tail.
            body = .54 * carrier + .21 * partial + .31 * sin(oscillator * 1.03)
            body += .74 * sin(oscillator * .517) * exp(-18 * t) + .21 * hiss
            if phase == "release" and .044 < t < .065:
                body *= .47
        elif profile == "fist" and phase == "impact":
            # Delayed curse aftershock, never played on the initial physical strike.
            body = .96 * sin(sub * 1.27) + .39 * partial + 1.55 * hiss * exp(-26 * t)
            body += .69 * carrier * exp(-45 * abs(t - .052))
        elif phase in ("impact", "release"):
            shock = exp(-40 * t) + .6 * exp(-65 * abs(t - .062))
            body += .73 * sin(sub) * exp(-5 * t) + 1.7 * noise * shock
            if profile == "black_flash":
                body *= .16 if .026 < t < .053 else 1.0
                body += .68 * sin(sub * .97) * exp(-33 * abs(t - .066))
            if profile == "domain":
                env = sin(pi * min(1., u * 2.8) * .5) * (1 - u)**1.3
        if not overlap:
            env *= min(1, t / .004, (duration - t) / .025)
        data.append(tanh((body + hiss * air * 1.65) * env))
    # Equal-power wrap. The first sample continues directly from the final oscillator/noise state.
    for i in range(overlap):
        angle = pi * .5 * i / overlap
        data[i] = data[n + i] * cos(angle) + data[i] * sin(angle)
    data = data[:n]
    dc = sum(data) / n
    data = [v - dc for v in data]
    rms = sqrt(sum(v * v for v in data) / n)
    gain = min(.16 / rms, .73 / max(map(abs, data)))
    samples = array("h", (round(32767 * v * gain) for v in data))
    if sys.byteorder != "little":
        samples.byteswap()
    return samples.tobytes()


def encode(pcm):
    return subprocess.run([
        "ffmpeg", "-nostdin", "-v", "error", "-f", "s16le", "-ar", str(RATE),
        "-ac", "1", "-i", "pipe:0", "-map_metadata", "-1", "-bitexact",
        "-c:a", "libvorbis", "-q:a", "4", "-f", "ogg", "pipe:1",
    ], input=pcm, stdout=subprocess.PIPE, check=True).stdout


def update_locale(locale, entries):
    path = ASSETS / "lang" / (locale + ".json")
    raw = path.read_bytes().decode("utf8")
    newline = "\r\n" if "\r\n" in raw else "\n"
    text = raw.replace("\r\n", "\n")
    text = re.sub(r'^  "subtitles\.cursedtech\.cue_[^"\n]+": .*?,\n', "", text, flags=re.M)
    anchor = re.search(r'^  "subtitles\.cursedtech\.shadow": .*?,\n', text, flags=re.M)
    if not anchor:
        raise ValueError(f"{locale}: missing subtitle insertion point")
    lines = "".join(f'  "{key}": {json.dumps(value, ensure_ascii=False)},\n' for key, value in entries.items())
    result = text[:anchor.end()] + lines + text[anchor.end():]
    assert json.loads(result) == json.loads(text) | entries
    path.write_bytes(result.replace("\n", newline).encode("utf8"))


def main():
    directory = ASSETS / "sounds/cursed"
    directory.mkdir(parents=True, exist_ok=True)
    sounds_path = ASSETS / "sounds.json"
    previous = json.loads(sounds_path.read_text(encoding="utf8"))
    events = {key: value for key, value in previous.items() if not key.startswith("cue_")}
    locales = {"en_us": {}, "ru_ru": {}}
    count = 0
    for profile, patch in PATCH.items():
        for phase, (_, distance, en, ru) in PHASE.items():
            if not supported(profile, phase):
                continue
            key = f"cue_{profile}_{phase}"
            subtitle = "subtitles.cursedtech." + key
            if profile == "domain":
                names = "Domain unfolds", "Раскрытие территории"
            elif profile == "fist" and phase == "impact":
                names = "Divergent fist: aftershock", "Расходящийся кулак: второй удар"
            elif profile in ("infinity", "clash", "jogo", "jogo_rumble"):
                names = patch[-2:]
            else:
                names = f"{patch[-2]}: {en}", f"{patch[-1]}: {ru}"
            locales["en_us"][subtitle], locales["ru_ru"][subtitle] = names
            clips = []
            for variation in range(2 if phase == "impact" else 1):
                name = profile + "_" + phase + ("_alt" if variation else "")
                data = encode(synth(profile, phase, variation))
                (directory / (name + ".ogg")).write_bytes(data)
                clips.append({"name": "cursedtech:cursed/" + name, "attenuation_distance": distance})
                count += 1
            events[key] = {"subtitle": subtitle, "sounds": clips}
    sounds_path.write_text(json.dumps(events, indent=2) + "\n", encoding="utf8")
    for locale, entries in locales.items():
        update_locale(locale, entries)
    print(f"Generated {count} Vorbis clips / {len(locales['en_us'])} events / 2 languages")


if __name__ == "__main__":
    main()
