# material-color-utilities (vendored subset)

The C++ HCT / dynamic-scheme code from
https://github.com/material-foundation/material-color-utilities (Apache-2.0,
see LICENSE), at the commit in VERSION. Only the files needed for the
TonalSpot, Vibrant and Expressive schemes are copied. ThemeBridge.cpp mixes
the three the same way material-3-expressive-qt's `tools/scheme-gen` does.

Local change: `cpp/utils/utils.cc`'s `HexFromArgb` uses `snprintf` instead
of Abseil's `StrCat`, so nothing here depends on Abseil.
