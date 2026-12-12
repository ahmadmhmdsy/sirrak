# CMake build for the ONNX Runtime seam of :engine:ocr.
#
# The ONNX Runtime native library is NOT built here and NOT bundled by this module: it is already
# packaged by the pinned sherpa-onnx AAR (engine/whisper/libs/sherpa-onnx-2.0.1.aar), whose
# libonnxruntime.so is the ORT 1.28.2 shared build. This file builds only the small JNI bridge
# (libsirrak_onnx.so), which resolves OrtGetApiBase at runtime with dlopen/dlsym. That keeps exactly
# one ORT native library in the APK and pins the C API to the same build sherpa-onnx links against.
cmake_minimum_required(VERSION 3.22.1)
project(sirrak_onnx CXX)

add_library(sirrak_onnx SHARED sirrak_onnx.cpp)

target_include_directories(sirrak_onnx PRIVATE ${CMAKE_CURRENT_SOURCE_DIR})

target_compile_features(sirrak_onnx PRIVATE cxx_std_17)
target_compile_options(sirrak_onnx PRIVATE -Wall -Wextra -fvisibility=hidden)

find_library(log-lib log)
target_link_libraries(sirrak_onnx ${log-lib} dl)
