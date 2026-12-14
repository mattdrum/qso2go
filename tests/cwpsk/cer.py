# SPDX-License-Identifier: GPL-3.0-or-later
"""Character error rate using bit-parallel Levenshtein distance."""


def normalise(text: str, mode: str) -> str:
    return " ".join((text.upper() if mode.lower() == "cw" else text).split())


def _distance(hyp: str, ref: str, semiglobal: bool) -> int:
    if not hyp:
        return 0 if semiglobal else len(ref)
    masks = {}
    for i, char in enumerate(hyp):
        masks[char] = masks.get(char, 0) | (1 << i)
    top = 1 << (len(hyp) - 1)
    positive, negative = -1, 0
    distance = best = len(hyp)
    for char in ref:
        equal = masks.get(char, 0)
        vertical = equal | negative
        horizontal = (((equal & positive) + positive) ^ positive) | equal
        plus = negative | ~(horizontal | positive)
        minus = positive & horizontal
        distance += bool(plus & top) - bool(minus & top)
        plus = (plus << 1) | (not semiglobal)
        minus <<= 1
        positive = minus | ~(vertical | plus)
        negative = plus & vertical
        best = min(best, distance)
    return best if semiglobal else distance


def _rate(distance: int, length: int) -> float:
    return distance / length if length else (float("inf") if distance else 0.0)


def cer(hyp: str, ref: str) -> float:
    return _rate(_distance(hyp, ref, False), len(ref))


def cer_semiglobal(hyp: str, ref: str) -> float:
    """Align all of hyp to a substring of ref, using the full ref length."""
    return _rate(_distance(hyp, ref, True), len(ref))
