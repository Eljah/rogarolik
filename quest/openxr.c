// The JNI bridge owns OpenXR handles and swapchains. No game logic lives here.
#define XR_USE_PLATFORM_ANDROID
#define XR_USE_GRAPHICS_API_OPENGL_ES
#include <jni.h>
#include <EGL/egl.h>
#include <GLES3/gl3.h>
#include <openxr/openxr.h>
#include <openxr/openxr_platform.h>
#include <math.h>
#include <string.h>
#include <stdio.h>
#include <stdlib.h>
#include <android/log.h>

#define JNI(name) Java_org_rogarolik_quest_QuestGame_##name
#define COUNT(a) (sizeof(a)/sizeof((a)[0]))
#define TRY(expr) do { XrResult e_=(expr); if(XR_FAILED(e_)){fail(env,#expr,e_);return;} }while(0)
#define STEP(expr) do { XrResult e_=(expr); if(XR_FAILED(e_)){fail(env,#expr,e_);return -1;} }while(0)
static void fail(JNIEnv *env,const char *s,int code){
 char message[300];snprintf(message,sizeof message,"%s (%d)",s,code);
 __android_log_print(ANDROID_LOG_ERROR,"RogarolikXR","%s",message);
 (*env)->ThrowNew(env,(*env)->FindClass(env,"java/lang/IllegalStateException"),message);
}
typedef struct {
 XrSwapchain chain;
 XrSwapchainImageOpenGLESKHR *images;
 GLuint depth,fbo;
 int w,h;
} Eye;
typedef struct {
 jobject activity;
 XrInstance instance;
 XrSession session;
 XrSpace local,aim[2];
 XrActionSet actions;
 XrAction stick[2],hand[2],keys[10];
 XrSessionState state;
 XrTime time,previous,resetAt;
 int running;
 Eye eyes[2];
 XrCompositionLayerProjectionView planes[2];
} Runtime;
static Runtime xr;
static const XrPosef identity={{0,0,0,1},{0,0,0}};
static void controls(JNIEnv *env){
 XrActionSetCreateInfo set={XR_TYPE_ACTION_SET_CREATE_INFO};
 strcpy(set.actionSetName,"game");strcpy(set.localizedActionSetName,"Rogarolik");
 TRY(xrCreateActionSet(xr.instance,&set,&xr.actions));
 // Keep keys in the same order as the JS bitset: A, B, X, Y, R/L grip,
 // left stick press, right trigger, right stick press, left trigger.
 const char *bindings[]={
  "/user/hand/left/input/thumbstick","/user/hand/right/input/thumbstick",
  "/user/hand/left/input/aim/pose","/user/hand/right/input/aim/pose",
  "/user/hand/right/input/a/click","/user/hand/right/input/b/click",
  "/user/hand/left/input/x/click","/user/hand/left/input/y/click",
  "/user/hand/right/input/squeeze/value","/user/hand/left/input/squeeze/value",
  "/user/hand/left/input/thumbstick/click","/user/hand/right/input/trigger/value",
  "/user/hand/right/input/thumbstick/click","/user/hand/left/input/trigger/value"
 };
 XrActionSuggestedBinding list[COUNT(bindings)];
 for(int i=0;i<COUNT(bindings);i++){
  XrActionCreateInfo ci={XR_TYPE_ACTION_CREATE_INFO};
  snprintf(ci.actionName,sizeof ci.actionName,"input_%d",i);
  snprintf(ci.localizedActionName,sizeof ci.localizedActionName,"Control %d",i);
  ci.actionType=i<2?XR_ACTION_TYPE_VECTOR2F_INPUT:i<4?XR_ACTION_TYPE_POSE_INPUT:
   (i==8||i==9||i==11||i==13)?XR_ACTION_TYPE_FLOAT_INPUT:XR_ACTION_TYPE_BOOLEAN_INPUT;
  XrAction *a=i<2?xr.stick+i:i<4?xr.hand+(i-2):xr.keys+(i-4);
  TRY(xrCreateAction(xr.actions,&ci,a));list[i].action=*a;
  TRY(xrStringToPath(xr.instance,bindings[i],&list[i].binding));
 }
 XrInteractionProfileSuggestedBinding profile={XR_TYPE_INTERACTION_PROFILE_SUGGESTED_BINDING};
 TRY(xrStringToPath(xr.instance,"/interaction_profiles/oculus/touch_controller",&profile.interactionProfile));
 profile.countSuggestedBindings=COUNT(bindings);profile.suggestedBindings=list;
 TRY(xrSuggestInteractionProfileBindings(xr.instance,&profile));
 XrSessionActionSetsAttachInfo attach={XR_TYPE_SESSION_ACTION_SETS_ATTACH_INFO};
 attach.countActionSets=1;attach.actionSets=&xr.actions;
 TRY(xrAttachSessionActionSets(xr.session,&attach));
 for(int i=0;i<2;i++){
  XrActionSpaceCreateInfo space={XR_TYPE_ACTION_SPACE_CREATE_INFO};
  space.action=xr.hand[i];space.poseInActionSpace=identity;
  TRY(xrCreateActionSpace(xr.session,&space,&xr.aim[i]));
 }
}
JNIEXPORT void JNICALL JNI(setup)(JNIEnv *env,jobject activity){
 JavaVM *vm;(*env)->GetJavaVM(env,&vm);
 xr.activity=(*env)->NewGlobalRef(env,activity);
 PFN_xrInitializeLoaderKHR init=NULL;
 TRY(xrGetInstanceProcAddr(XR_NULL_HANDLE,"xrInitializeLoaderKHR",(PFN_xrVoidFunction*)&init));
 XrLoaderInitInfoAndroidKHR loader={XR_TYPE_LOADER_INIT_INFO_ANDROID_KHR};
 loader.applicationVM=vm;loader.applicationContext=xr.activity;
 TRY(init((const XrLoaderInitInfoBaseHeaderKHR*)&loader));
 XrInstanceCreateInfoAndroidKHR android={XR_TYPE_INSTANCE_CREATE_INFO_ANDROID_KHR};
 android.applicationVM=vm;android.applicationActivity=xr.activity;
 const char *extensions[]={XR_KHR_ANDROID_CREATE_INSTANCE_EXTENSION_NAME,XR_KHR_OPENGL_ES_ENABLE_EXTENSION_NAME};
 XrInstanceCreateInfo info={XR_TYPE_INSTANCE_CREATE_INFO};
 info.next=&android;info.enabledExtensionCount=COUNT(extensions);info.enabledExtensionNames=extensions;
 strcpy(info.applicationInfo.applicationName,"Rogarolik VR");
 info.applicationInfo.applicationVersion=1;info.applicationInfo.apiVersion=XR_MAKE_VERSION(1,0,0);
 TRY(xrCreateInstance(&info,&xr.instance));
 XrSystemGetInfo get={XR_TYPE_SYSTEM_GET_INFO};get.formFactor=XR_FORM_FACTOR_HEAD_MOUNTED_DISPLAY;
 XrSystemId id;TRY(xrGetSystem(xr.instance,&get,&id));
 PFN_xrGetOpenGLESGraphicsRequirementsKHR req=NULL;
 TRY(xrGetInstanceProcAddr(xr.instance,"xrGetOpenGLESGraphicsRequirementsKHR",(PFN_xrVoidFunction*)&req));
 XrGraphicsRequirementsOpenGLESKHR requirements={XR_TYPE_GRAPHICS_REQUIREMENTS_OPENGL_ES_KHR};
 TRY(req(xr.instance,id,&requirements));
 XrGraphicsBindingOpenGLESAndroidKHR gl={XR_TYPE_GRAPHICS_BINDING_OPENGL_ES_ANDROID_KHR};
 gl.display=eglGetCurrentDisplay();gl.context=eglGetCurrentContext();
 EGLint configId,n;
 if(!eglQueryContext(gl.display,gl.context,EGL_CONFIG_ID,&configId)){fail(env,"eglQueryContext",eglGetError());return;}
 EGLint attrs[]={EGL_CONFIG_ID,configId,EGL_NONE};
 if(!eglChooseConfig(gl.display,attrs,&gl.config,1,&n)||!n){fail(env,"eglChooseConfig",eglGetError());return;}
 XrSessionCreateInfo session={XR_TYPE_SESSION_CREATE_INFO};
 session.systemId=id;session.next=&gl;TRY(xrCreateSession(xr.instance,&session,&xr.session));
 XrReferenceSpaceCreateInfo space={XR_TYPE_REFERENCE_SPACE_CREATE_INFO};
 space.referenceSpaceType=XR_REFERENCE_SPACE_TYPE_LOCAL;space.poseInReferenceSpace=identity;
 TRY(xrCreateReferenceSpace(xr.session,&space,&xr.local));
 controls(env);if((*env)->ExceptionCheck(env))return;
 uint32_t count;
 XrViewConfigurationView cfg[2]={{XR_TYPE_VIEW_CONFIGURATION_VIEW},{XR_TYPE_VIEW_CONFIGURATION_VIEW}};
 TRY(xrEnumerateViewConfigurationViews(xr.instance,id,XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO,2,&count,cfg));
 if(count!=2){fail(env,"Stereo views",count);return;}
 int64_t formats[128];TRY(xrEnumerateSwapchainFormats(xr.session,128,&count,formats));
 int64_t format=GL_SRGB8_ALPHA8;
 for(int j=0;j<count;j++)if(formats[j]==GL_RGBA8)format=GL_RGBA8;
 for(int i=0;i<2;i++){
  Eye *e=&xr.eyes[i];e->w=cfg[i].recommendedImageRectWidth*4/5;e->h=cfg[i].recommendedImageRectHeight*4/5;
  XrSwapchainCreateInfo ci={XR_TYPE_SWAPCHAIN_CREATE_INFO};
  ci.usageFlags=XR_SWAPCHAIN_USAGE_COLOR_ATTACHMENT_BIT|XR_SWAPCHAIN_USAGE_SAMPLED_BIT;
  ci.format=format;ci.sampleCount=ci.arraySize=ci.faceCount=ci.mipCount=1;ci.width=e->w;ci.height=e->h;
  TRY(xrCreateSwapchain(xr.session,&ci,&e->chain));
  TRY(xrEnumerateSwapchainImages(e->chain,0,&count,NULL));
  e->images=calloc(count,sizeof *e->images);
  if(!e->images){fail(env,"swapchain memory",0);return;}
  for(int j=0;j<count;j++)e->images[j].type=XR_TYPE_SWAPCHAIN_IMAGE_OPENGL_ES_KHR;
  TRY(xrEnumerateSwapchainImages(e->chain,count,&count,(XrSwapchainImageBaseHeader*)e->images));
  glGenFramebuffers(1,&e->fbo);glGenRenderbuffers(1,&e->depth);
  glBindRenderbuffer(GL_RENDERBUFFER,e->depth);glRenderbufferStorage(GL_RENDERBUFFER,GL_DEPTH_COMPONENT24,e->w,e->h);
  XrCompositionLayerProjectionView *plane=xr.planes+i;
  plane->type=XR_TYPE_COMPOSITION_LAYER_PROJECTION_VIEW;plane->subImage.swapchain=e->chain;
  plane->subImage.imageRect.extent=(XrExtent2Di){e->w,e->h};
 }
 glBindRenderbuffer(GL_RENDERBUFFER,0);
}
static void pose(float *p,XrPosef f){
 p[0]=f.position.x;p[1]=f.position.y;p[2]=f.position.z;
 p[3]=f.orientation.x;p[4]=f.orientation.y;p[5]=f.orientation.z;p[6]=f.orientation.w;
}
static void projection(float *p,XrFovf f){
 float l=tanf(f.angleLeft),r=tanf(f.angleRight),u=tanf(f.angleUp),d=tanf(f.angleDown);
 const float near=.035f,far=720;
 p[0]=2/(r-l);p[5]=2/(u-d);p[8]=(r+l)/(r-l);p[9]=(u+d)/(u-d);
 p[10]=-(far+near)/(far-near);p[11]=-1;p[14]=-2*far*near/(far-near);
}
static XrResult endFrame(int render){
 XrCompositionLayerProjection layer={XR_TYPE_COMPOSITION_LAYER_PROJECTION};
 layer.space=xr.local;layer.viewCount=2;layer.views=xr.planes;
 const XrCompositionLayerBaseHeader *layers[]={(const XrCompositionLayerBaseHeader*)&layer};
 XrFrameEndInfo end={XR_TYPE_FRAME_END_INFO};
 end.environmentBlendMode=XR_ENVIRONMENT_BLEND_MODE_OPAQUE;end.displayTime=xr.time;
 end.layerCount=render;end.layers=layers;return xrEndFrame(xr.session,&end);
}
JNIEXPORT jint JNICALL JNI(waitFrame)(JNIEnv *env,jobject activity,jfloatArray data){
 XrEventDataBuffer ev={XR_TYPE_EVENT_DATA_BUFFER};
 while(xrPollEvent(xr.instance,&ev)==XR_SUCCESS){
  if(ev.type==XR_TYPE_EVENT_DATA_INSTANCE_LOSS_PENDING)return -1;
  if(ev.type==XR_TYPE_EVENT_DATA_REFERENCE_SPACE_CHANGE_PENDING){
   const XrEventDataReferenceSpaceChangePending *change=(const XrEventDataReferenceSpaceChangePending*)&ev;
   if(change->referenceSpaceType==XR_REFERENCE_SPACE_TYPE_LOCAL)xr.resetAt=change->changeTime;
  }
  if(ev.type==XR_TYPE_EVENT_DATA_SESSION_STATE_CHANGED){
   xr.state=((XrEventDataSessionStateChanged*)&ev)->state;
   switch(xr.state){
    case XR_SESSION_STATE_READY:{
     XrSessionBeginInfo b={XR_TYPE_SESSION_BEGIN_INFO};
     b.primaryViewConfigurationType=XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO;
     STEP(xrBeginSession(xr.session,&b));xr.running=1;break;
    }
    case XR_SESSION_STATE_STOPPING:
     STEP(xrEndSession(xr.session));xr.running=0;xr.previous=0;break;
    case XR_SESSION_STATE_LOSS_PENDING:case XR_SESSION_STATE_EXITING:return -1;
    default:break;
   }
  }
  ev.type=XR_TYPE_EVENT_DATA_BUFFER;ev.next=NULL;
 }
 if(!xr.running)return 0;
 XrFrameWaitInfo w={XR_TYPE_FRAME_WAIT_INFO};XrFrameState f={XR_TYPE_FRAME_STATE};
 STEP(xrWaitFrame(xr.session,&w,&f));xr.time=f.predictedDisplayTime;
 XrFrameBeginInfo b={XR_TYPE_FRAME_BEGIN_INFO};STEP(xrBeginFrame(xr.session,&b));
 if(!f.shouldRender){xr.previous=0;STEP(endFrame(0));return 0;}
 XrViewLocateInfo li={XR_TYPE_VIEW_LOCATE_INFO};li.space=xr.local;li.displayTime=xr.time;
 li.viewConfigurationType=XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO;
 XrView views[2]={{XR_TYPE_VIEW},{XR_TYPE_VIEW}};XrViewState vs={XR_TYPE_VIEW_STATE};uint32_t count;
 STEP(xrLocateViews(xr.session,&li,&vs,2,&count,views));
 if(count!=2||!(vs.viewStateFlags&XR_VIEW_STATE_ORIENTATION_VALID_BIT)||
    !(vs.viewStateFlags&XR_VIEW_STATE_POSITION_VALID_BIT)){xr.previous=0;STEP(endFrame(0));return 0;}
 float a[66]={0};
 if(xr.previous)a[18]=(xr.time-xr.previous)*1e-9f;
 xr.previous=xr.time;
 for(int i=0;i<2;i++){
  xr.planes[i].pose=views[i].pose;xr.planes[i].fov=views[i].fov;
  pose(a+20+23*i,views[i].pose);projection(a+27+23*i,views[i].fov);
 }
 if(xr.state!=XR_SESSION_STATE_FOCUSED)a[3]=4;
 if(xr.state==XR_SESSION_STATE_FOCUSED){
  XrActiveActionSet active={xr.actions,XR_NULL_PATH};
  XrActionsSyncInfo sync={XR_TYPE_ACTIONS_SYNC_INFO};sync.countActiveActionSets=1;sync.activeActionSets=&active;
  STEP(xrSyncActions(xr.session,&sync));
  XrActionStateGetInfo gi={XR_TYPE_ACTION_STATE_GET_INFO};
  for(int i=0;i<2;i++){
   gi.action=xr.stick[i];XrActionStateVector2f v={XR_TYPE_ACTION_STATE_VECTOR2F};
   STEP(xrGetActionStateVector2f(xr.session,&gi,&v));
   if(v.isActive){if(i==0){a[0]=v.currentState.y;a[19]=v.currentState.x;}else a[1]=v.currentState.x;}
   gi.action=xr.hand[i];XrActionStatePose p={XR_TYPE_ACTION_STATE_POSE};
   STEP(xrGetActionStatePose(xr.session,&gi,&p));
   if(p.isActive){
    XrSpaceLocation loc={XR_TYPE_SPACE_LOCATION};
    STEP(xrLocateSpace(xr.aim[i],xr.local,xr.time,&loc));
    if((loc.locationFlags&XR_SPACE_LOCATION_POSITION_VALID_BIT)&&(loc.locationFlags&XR_SPACE_LOCATION_ORIENTATION_VALID_BIT)){
     a[3]+=1<<i;pose(a+4+7*i,loc.pose);
    }
   }
  }
  for(int i=0;i<10;i++){
   gi.action=xr.keys[i];
   if(i==4||i==5||i==7||i==9){
    XrActionStateFloat v={XR_TYPE_ACTION_STATE_FLOAT};STEP(xrGetActionStateFloat(xr.session,&gi,&v));
    if(v.isActive&&v.currentState>.65f)a[2]+=1<<i;
   }else{
    XrActionStateBoolean v={XR_TYPE_ACTION_STATE_BOOLEAN};STEP(xrGetActionStateBoolean(xr.session,&gi,&v));
    if(v.isActive&&v.currentState)a[2]+=1<<i;
   }
  }
 }
 // The new local space takes effect at a specific predicted display time.
 // Re-anchor only once the sampled poses belong to that new space.
 int reset=xr.resetAt && xr.time>=xr.resetAt;
 if(reset){xr.resetAt=0;a[18]=0;}
 (*env)->SetFloatArrayRegion(env,data,0,66,a);return reset?2:1;
}
JNIEXPORT void JNICALL JNI(acquire)(JNIEnv *env,jobject obj,jint i){
 Eye *e=xr.eyes+i;uint32_t index;
 XrSwapchainImageAcquireInfo ai={XR_TYPE_SWAPCHAIN_IMAGE_ACQUIRE_INFO};
 TRY(xrAcquireSwapchainImage(e->chain,&ai,&index));
 XrSwapchainImageWaitInfo wi={XR_TYPE_SWAPCHAIN_IMAGE_WAIT_INFO};wi.timeout=XR_INFINITE_DURATION;
 TRY(xrWaitSwapchainImage(e->chain,&wi));
 glBindFramebuffer(GL_FRAMEBUFFER,e->fbo);
 glFramebufferTexture2D(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_TEXTURE_2D,e->images[index].image,0);
 glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_DEPTH_ATTACHMENT,GL_RENDERBUFFER,e->depth);
 GLenum status=glCheckFramebufferStatus(GL_FRAMEBUFFER);
 if(status!=GL_FRAMEBUFFER_COMPLETE){fail(env,"Framebuffer",status);return;}
 glViewport(0,0,e->w,e->h);glDisable(GL_SCISSOR_TEST);glDepthMask(GL_TRUE);
 glClearColor(248.f/255,160.f/255,108.f/255,1);glClear(GL_COLOR_BUFFER_BIT|GL_DEPTH_BUFFER_BIT);
}
JNIEXPORT void JNICALL JNI(release)(JNIEnv *env,jobject obj,jint i){
 glBindFramebuffer(GL_FRAMEBUFFER,0);glFlush();
 XrSwapchainImageReleaseInfo r={XR_TYPE_SWAPCHAIN_IMAGE_RELEASE_INFO};
 TRY(xrReleaseSwapchainImage(xr.eyes[i].chain,&r));
}
JNIEXPORT void JNICALL JNI(submit)(JNIEnv *env,jobject obj){TRY(endFrame(1));}
JNIEXPORT void JNICALL JNI(shutdown)(JNIEnv *env,jobject obj){
 for(int i=0;i<2;i++){
  Eye *e=xr.eyes+i;
  glDeleteFramebuffers(1,&e->fbo);glDeleteRenderbuffers(1,&e->depth);
  free(e->images);
 }
 if(xr.instance)xrDestroyInstance(xr.instance);
 if(xr.activity)(*env)->DeleteGlobalRef(env,xr.activity);
 memset(&xr,0,sizeof xr);
}
