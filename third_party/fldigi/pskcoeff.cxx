// ----------------------------------------------------------------------------
// Copyright (C) 2014
//              David Freese, W1HKJ
//
// This file is part of fldigi
//
// fldigi is free software; you can redistribute it and/or modify
// it under the terms of the GNU General Public License as published by
// the Free Software Foundation; either version 3 of the License, or
// (at your option) any later version.
//
// fldigi is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
// GNU General Public License for more details.
//
// You should have received a copy of the GNU General Public License
// along with this program.  If not, see <http://www.gnu.org/licenses/>.
// ----------------------------------------------------------------------------
// Modified for QSO2Go: Keep the two receive FIRs used by PSK31 and PSK63.

#include "receive.h"
#include <cmath>

namespace q2g::fldigi {

// The raised-cosine coefficients come from the Linux PSK31 soundcard
// modem work of Hansi Reiser, DL9RDZ, based on G0TJZ's TMC320C50 code.
const double pskcore_filter[65] = {
	4.3453566e-005,		//0
	-0.00049122414,		//1
	-0.00078771292,		//2
	-0.0013507826,		//3
	-0.0021287814,		//4
	-0.003133466,		//5
	-0.004366817,		//6
	-0.0058112187,		//7
	-0.0074249976,		//8
	-0.0091398882,		//9
	-0.010860157,		//10
	-0.012464086,		//11
	-0.013807772,		//12
	-0.014731191,		//13
	-0.015067057,		//14
	-0.014650894,		//15
	-0.013333425,		//16
	-0.01099166,		//17
	-0.0075431246,		//18
	-0.0029527849,		//19
	0.0027546292,		//20
	0.0094932775,		//21
	0.017113308,		//22
	0.025403511,		//23
	0.034099681,		//24
	0.042895839,		//25
	0.051458575,		//26
	0.059444853,		//27
	0.066521003,		//28
	0.072381617,		//29
	0.076767694,		//30
	0.079481619,		//31
	0.080420311,		//32
	0.079481619,		//33
	0.076767694,		//34
	0.072381617,		//35
	0.066521003,		//36
	0.059444853,		//37
	0.051458575,		//38
	0.042895839,		//39
	0.034099681,		//40
	0.025403511,		//41
	0.017113308,		//42
	0.0094932775,		//43
	0.0027546292,		//44
	-0.0029527849,		//45
	-0.0075431246,		//46
	-0.01099166,		//47
	-0.013333425,		//48
	-0.014650894,		//49
	-0.015067057,		//50
	-0.014731191,		//51
	-0.013807772,		//52
	-0.012464086,		//53
	-0.010860157,		//54
	-0.0091398882,		//55
	-0.0074249976,		//56
	-0.0058112187,		//57
	-0.004366817,		//58
	-0.003133466,		//59
	-0.0021287814,		//60
	-0.0013507826,		//61
	-0.00078771292,		//62
	-0.00049122414,		//63
	4.3453566e-005		//64
  };

void raisedcosfilt(double *firc, int len)
{
	double k1 = M_PI * 2.0 / len;
	double k2 = 2.0 * len;

	for (int i = 0; i <= len; i++)
		firc[i] = ( 1.0 - cos( k1 * i ) ) / k2;
}

}
