#include <jni.h>
#include <android/bitmap.h>
#include <algorithm>
#include <cmath>
#include <cstdint>

struct Plane {
    uint8_t* data;
    int row, pixel;
    bool fits(JNIEnv* env, jobject buffer, int x, int y) const {
        return data && row>0 && pixel>0 &&
            int64_t(y)*row+int64_t(x)*pixel < env->GetDirectBufferCapacity(buffer);
    }
    int at(int x, int y) const { return data[int64_t(y)*row+int64_t(x)*pixel]; }
};

extern "C" JNIEXPORT jboolean JNICALL
Java_app_runscope_mobile_data_FrameReader_convert(JNIEnv* env, jobject, jobject bitmap,
        jobject by, jobject bu, jobject bv, jint yr, jint yp, jint ur, jint up, jint vr, jint vp,
        jint left,jint top,jint w,jint h,jint rotation,jboolean full,jboolean hd) {
    AndroidBitmapInfo dst{};
    if (AndroidBitmap_getInfo(env,bitmap,&dst) || dst.format!=ANDROID_BITMAP_FORMAT_RGBA_8888 ||
        dst.width==0 || dst.height==0 || left<0 || top<0 || w<2 || h<2 ||
        int64_t(w)+left>16384 || int64_t(h)+top>16384) return false;
    Plane y{(uint8_t*)env->GetDirectBufferAddress(by),yr,yp};
    Plane u{(uint8_t*)env->GetDirectBufferAddress(bu),ur,up};
    Plane v{(uint8_t*)env->GetDirectBufferAddress(bv),vr,vp};
    int maxX=left+w-1,maxY=top+h-1;
    if (!y.fits(env,by,maxX,maxY) || !u.fits(env,bu,maxX/2,maxY/2) ||
        !v.fits(env,bv,maxX/2,maxY/2)) return false;
    void* addr=nullptr;
    if(AndroidBitmap_lockPixels(env,bitmap,&addr)) return false;
    const int dw=dst.width,dh=dst.height;
    const bool swap=rotation==90 || rotation==270;
    const int ow=swap?dh:dw,oh=swap?dw:dh;
    const float kr=hd?.2126f:.299f,kb=hd?.0722f:.114f;
    const float r=2*(1-kr)*(full?1:255.f/224), b=2*(1-kb)*(full?1:255.f/224);
    const float gu=kb*b/(1-kr-kb),gv=kr*r/(1-kr-kb);
    auto clip=[](float f)->uint8_t {return std::clamp(int(f+.5f),0,255);};
    for (int j=0;j<oh;j++) {
        const float fy=std::clamp((j+.5f)*h/oh-.5f,0.f,float(h-1))+top;
        const int y0=int(fy),y1=std::min(y0+1,maxY),cy=int(fy+.5f)/2;
        for (int i=0;i<ow;i++) {
            const float fx=std::clamp((i+.5f)*w/ow-.5f,0.f,float(w-1))+left;
            const int x0=int(fx),x1=std::min(x0+1,maxX),cx=int(fx+.5f)/2;
            const float p=y.at(x0,y0)+(fx-x0)*(y.at(x1,y0)-y.at(x0,y0));
            const float q=y.at(x0,y1)+(fx-x0)*(y.at(x1,y1)-y.at(x0,y1));
            const float l=(p+(fy-y0)*(q-p)-(full?0:16))*(full?1:255.f/219);
            const int du=u.at(cx,cy)-128,dv=v.at(cx,cy)-128;
            int x=i,yy=j;
            if(rotation==90){x=dw-1-j;yy=i;}
            if(rotation==180){x=dw-1-i;yy=dh-1-j;}
            if(rotation==270){x=j;yy=dh-1-i;}
            auto out=static_cast<uint8_t*>(addr)+yy*dst.stride+x*4;
            out[0]=clip(l+r*dv);out[1]=clip(l-gu*du-gv*dv);out[2]=clip(l+b*du);out[3]=255;
        }
    }
    AndroidBitmap_unlockPixels(env,bitmap);
    return true;
}
