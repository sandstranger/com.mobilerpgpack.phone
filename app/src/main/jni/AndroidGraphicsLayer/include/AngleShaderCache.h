#pragma once
#ifndef __cplusplus
#include <stdbool.h>
#endif

#ifdef __cplusplus
extern "C" {
#endif

bool angle_blobcache_install(const char* namespace_name);
// whether the launcher runs this game on ANGLE (setAngleState): gl4es then drives libGLESv2_angle.so
bool angle_enabled(void);
void angle_blobcache_shutdown(void);

#ifdef __cplusplus
}
#endif