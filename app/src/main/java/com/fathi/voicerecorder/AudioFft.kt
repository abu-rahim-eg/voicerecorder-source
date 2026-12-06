package com.fathi.voicerecorder

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** In-place radix-2 FFT. Inverse includes 1/N normalization. */
internal object AudioFft {
    fun transform(real: DoubleArray, imaginary: DoubleArray, inverse: Boolean=false) {
        val n=real.size
        require(n>0 && n==imaginary.size)
        if (n==320) { transform320(real,imaginary,inverse);return }
        require(n and (n-1)==0)
        var j=0
        for (i in 1 until n) {
            var bit=n shr 1
            while (j and bit != 0) { j=j xor bit;bit=bit shr 1 }
            j=j xor bit
            if (i<j) { var t=real[i];real[i]=real[j];real[j]=t;t=imaginary[i];imaginary[i]=imaginary[j];imaginary[j]=t }
        }
        var size=2
        while (size<=n) {
            val angle=(if (inverse) 2 else -2)*PI/size
            val wr=cos(angle);val wi=sin(angle)
            for (start in 0 until n step size) {
                var ur=1.0;var ui=0.0
                for (k in 0 until size/2) {
                    val a=start+k;val b=a+size/2
                    val tr=ur*real[b]-ui*imaginary[b];val ti=ur*imaginary[b]+ui*real[b]
                    real[b]=real[a]-tr;imaginary[b]=imaginary[a]-ti;real[a]+=tr;imaginary[a]+=ti
                    val next=ur*wr-ui*wi;ui=ur*wi+ui*wr;ur=next
                }
            }
            size=size shl 1
        }
        if (inverse) for (i in real.indices) { real[i]=real[i]/n;imaginary[i]=imaginary[i]/n }
    }
    /** 320 = 5 x 64, preserving the NSNet2 16k owner's FFT size rather than silently zero-padding. */
    private fun transform320(real: DoubleArray, imaginary: DoubleArray, inverse: Boolean) {
        val rr=Array(5) { r -> DoubleArray(64) { real[r+5*it] } }
        val ii=Array(5) { r -> DoubleArray(64) { imaginary[r+5*it] } }
        repeat(5) { transform(rr[it],ii[it],inverse) }
        for (k in 0 until 320) {
            var re=0.0;var im=0.0
            for (r in 0 until 5) {
                val angle=(if(inverse) 2 else -2)*PI*r*k/320
                val c=cos(angle);val s=sin(angle)
                re+=rr[r][k%64]*c-ii[r][k%64]*s
                im+=rr[r][k%64]*s+ii[r][k%64]*c
            }
            real[k]=re/(if(inverse) 5 else 1);imaginary[k]=im/(if(inverse) 5 else 1)
        }
    }

}
