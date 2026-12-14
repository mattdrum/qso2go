// Minimal declaration for the unmodified JS8Call-improved JSC_map.cpp.
// (C) 2018 Jordan Sherer <kn4crd@gmail.com> - All Rights Reserved
// SPDX-License-Identifier: GPL-3.0-or-later
#pragma once
#include <cstdint>
struct Tuple { const char *str; uint32_t size; uint32_t index; };
struct JSC { static const Tuple map[262144]; };
