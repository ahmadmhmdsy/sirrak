// JNI bridge to the ONNX Runtime C API that sherpa-onnx already packages.
//
// Why this shape:
//  * the APK may contain exactly one libonnxruntime.so. sherpa-onnx's AAR supplies it (ORT 1.28.2);
//    this bridge does not link it at build time, it resolves OrtGetApiBase at runtime with
//    dlopen/dlsym, so there is no duplicate native library and no version negotiation between two
//    ORT copies.
//  * the C API header is the matching 1.28.2 header, vendored under onnx/ and pinned to it; the
//    runtime version check refuses a mismatch with a readable message instead of failing deeper.
//  * the wrapper is deliberately narrow (float tensors, one input, one output) because the first
//    consumer is the Arabic OCR Nano detector/recognizer. A wider runtime seam can grow from here.
#include <jni.h>
#include <android/log.h>
#include <dlfcn.h>

#include <cstdint>
#include <mutex>
#include <string>
#include <vector>

#include "onnx/onnxruntime_c_api.h"

#define LOG_TAG "sirrak-onnx"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {

constexpr const char* kOrtLibrary = "libonnxruntime.so";

struct Runtime {
    const OrtApi* api = nullptr;
    OrtEnv* env = nullptr;
    std::string version;
};

Runtime g_runtime;
std::mutex g_runtimeMutex;

void throwIllegalState(JNIEnv* env, const std::string& message) {
    jclass clazz = env->FindClass("java/lang/IllegalStateException");
    if (clazz != nullptr) {
        env->ThrowNew(clazz, message.c_str());
    }
}

bool checkStatus(JNIEnv* env, OrtStatus* status, const char* action) {
    if (status == nullptr) {
        return true;
    }
    const char* detail = g_runtime.api != nullptr ? g_runtime.api->GetErrorMessage(status) : "unknown";
    std::string message = std::string(action) + ": " + (detail != nullptr ? detail : "unknown");
    if (g_runtime.api != nullptr) {
        g_runtime.api->ReleaseStatus(status);
    }
    throwIllegalState(env, message);
    return false;
}

std::string jstringToString(JNIEnv* env, jstring value) {
    if (value == nullptr) {
        return {};
    }
    const char* chars = env->GetStringUTFChars(value, nullptr);
    if (chars == nullptr) {
        return {};
    }
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

jobjectArray toStringArray(JNIEnv* env, const std::vector<std::string>& names) {
    jclass stringClass = env->FindClass("java/lang/String");
    if (stringClass == nullptr) {
        return nullptr;
    }
    jobjectArray array = env->NewObjectArray(static_cast<jsize>(names.size()), stringClass, nullptr);
    if (array == nullptr) {
        return nullptr;
    }
    for (size_t index = 0; index < names.size(); index++) {
        jstring value = env->NewStringUTF(names[index].c_str());
        if (value == nullptr) {
            return nullptr;
        }
        env->SetObjectArrayElement(array, static_cast<jsize>(index), value);
        env->DeleteLocalRef(value);
    }
    return array;
}

jobjectArray toShapeArray(JNIEnv* env, const std::vector<std::vector<int64_t>>& shapes) {
    jclass longArrayClass = env->FindClass("[J");
    if (longArrayClass == nullptr) {
        return nullptr;
    }
    jobjectArray array = env->NewObjectArray(static_cast<jsize>(shapes.size()), longArrayClass, nullptr);
    if (array == nullptr) {
        return nullptr;
    }
    for (size_t index = 0; index < shapes.size(); index++) {
        const std::vector<int64_t>& shape = shapes[index];
        jlongArray row = env->NewLongArray(static_cast<jsize>(shape.size()));
        if (row == nullptr) {
            return nullptr;
        }
        if (!shape.empty()) {
            env->SetLongArrayRegion(row, 0, static_cast<jsize>(shape.size()), shape.data());
        }
        env->SetObjectArrayElement(array, static_cast<jsize>(index), row);
        env->DeleteLocalRef(row);
    }
    return array;
}

bool loadRuntime(JNIEnv* env, std::string& error) {
    std::lock_guard<std::mutex> lock(g_runtimeMutex);
    if (g_runtime.api != nullptr) {
        return true;
    }
    // sherpa-onnx's libonnxruntime.so is packaged in the APK next to this library. The Kotlin side
    // calls System.loadLibrary("onnxruntime") first, so this dlopen normally returns the already
    // loaded handle; plain dlopen also covers a build where the library is loaded on first use.
    void* handle = dlopen(kOrtLibrary, RTLD_NOW | RTLD_LOCAL);
    if (handle == nullptr) {
        const char* detail = dlerror();
        error = std::string("cannot load ") + kOrtLibrary + ": " + (detail != nullptr ? detail : "unknown");
        return false;
    }
    auto getApiBase = reinterpret_cast<const OrtApiBase* (*)()>(dlsym(handle, "OrtGetApiBase"));
    if (getApiBase == nullptr) {
        error = "libonnxruntime.so does not export OrtGetApiBase";
        return false;
    }
    const OrtApiBase* apiBase = getApiBase();
    const char* version = apiBase->GetVersionString();
    const OrtApi* api = apiBase->GetApi(ORT_API_VERSION);
    if (api == nullptr) {
        error = std::string("onnxruntime native API version is ") + (version != nullptr ? version : "unknown") +
                " but this bridge was compiled for ORT_API_VERSION " + std::to_string(ORT_API_VERSION);
        return false;
    }
    OrtEnv* ortEnv = nullptr;
    OrtStatus* status = api->CreateEnv(ORT_LOGGING_LEVEL_WARNING, "sirrak", &ortEnv);
    if (status != nullptr) {
        error = std::string("cannot create the onnxruntime environment: ") + api->GetErrorMessage(status);
        api->ReleaseStatus(status);
        return false;
    }
    g_runtime.api = api;
    g_runtime.env = ortEnv;
    g_runtime.version = version != nullptr ? version : "unknown";
    LOGI("onnxruntime %s initialised (ORT_API_VERSION %d)", g_runtime.version.c_str(), ORT_API_VERSION);
    (void)env;
    return true;
}

OrtSession* sessionFrom(jlong handle) {
    return reinterpret_cast<OrtSession*>(static_cast<intptr_t>(handle));
}

std::vector<std::string> namesFor(JNIEnv* env, jlong handle, bool inputs) {
    std::vector<std::string> names;
    OrtSession* session = sessionFrom(handle);
    if (session == nullptr) {
        throwIllegalState(env, "onnx session is closed");
        return names;
    }
    size_t count = 0;
    bool ok = inputs ? checkStatus(env, g_runtime.api->SessionGetInputCount(session, &count), "input count")
                     : checkStatus(env, g_runtime.api->SessionGetOutputCount(session, &count), "output count");
    if (!ok) {
        return names;
    }
    OrtAllocator* allocator = nullptr;
    if (!checkStatus(env, g_runtime.api->GetAllocatorWithDefaultOptions(&allocator), "allocator")) {
        return names;
    }
    for (size_t index = 0; index < count; index++) {
        char* name = nullptr;
        OrtStatus* status = inputs ? g_runtime.api->SessionGetInputName(session, index, allocator, &name)
                                   : g_runtime.api->SessionGetOutputName(session, index, allocator, &name);
        if (!checkStatus(env, status, inputs ? "input name" : "output name")) {
            break;
        }
        names.emplace_back(name != nullptr ? name : "");
        if (name != nullptr) {
            (void)g_runtime.api->AllocatorFree(allocator, name);
        }
    }
    return names;
}

std::vector<std::vector<int64_t>> shapesFor(JNIEnv* env, jlong handle, bool inputs) {
    std::vector<std::vector<int64_t>> shapes;
    OrtSession* session = sessionFrom(handle);
    if (session == nullptr) {
        throwIllegalState(env, "onnx session is closed");
        return shapes;
    }
    size_t count = 0;
    bool counted = inputs ? checkStatus(env, g_runtime.api->SessionGetInputCount(session, &count), "input count")
                          : checkStatus(env, g_runtime.api->SessionGetOutputCount(session, &count), "output count");
    if (!counted) {
        return shapes;
    }
    for (size_t index = 0; index < count; index++) {
        OrtTypeInfo* typeInfo = nullptr;
        OrtStatus* status = inputs ? g_runtime.api->SessionGetInputTypeInfo(session, index, &typeInfo)
                                   : g_runtime.api->SessionGetOutputTypeInfo(session, index, &typeInfo);
        if (!checkStatus(env, status, inputs ? "input type" : "output type")) {
            break;
        }
        const OrtTensorTypeAndShapeInfo* tensorInfo = nullptr;
        status = g_runtime.api->CastTypeInfoToTensorInfo(typeInfo, &tensorInfo);
        if (!checkStatus(env, status, "tensor type info")) {
            g_runtime.api->ReleaseTypeInfo(typeInfo);
            break;
        }
        size_t dimensions = 0;
        if (!checkStatus(env, g_runtime.api->GetDimensionsCount(tensorInfo, &dimensions), "dimension count")) {
            g_runtime.api->ReleaseTypeInfo(typeInfo);
            break;
        }
        std::vector<int64_t> shape(dimensions, 0);
        if (dimensions > 0 &&
            !checkStatus(env, g_runtime.api->GetDimensions(tensorInfo, shape.data(), dimensions), "dimensions")) {
            g_runtime.api->ReleaseTypeInfo(typeInfo);
            break;
        }
        g_runtime.api->ReleaseTypeInfo(typeInfo);
        shapes.push_back(std::move(shape));
    }
    return shapes;
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeInit(JNIEnv* env, jobject /*thiz*/) {
    std::string error;
    if (!loadRuntime(env, error)) {
        return env->NewStringUTF(error.c_str());
    }
    return nullptr;
}

extern "C" JNIEXPORT jstring JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeVersion(JNIEnv* env, jobject /*thiz*/) {
    return env->NewStringUTF(g_runtime.version.c_str());
}

extern "C" JNIEXPORT jlong JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeCreateSession(JNIEnv* env, jobject /*thiz*/,
                                                               jstring modelPath, jint intraThreads) {
    std::string path = jstringToString(env, modelPath);
    if (path.empty()) {
        throwIllegalState(env, "model path is empty");
        return 0;
    }
    OrtSessionOptions* options = nullptr;
    if (!checkStatus(env, g_runtime.api->CreateSessionOptions(&options), "create session options")) {
        return 0;
    }
    if (intraThreads > 0 &&
        !checkStatus(env, g_runtime.api->SetIntraOpNumThreads(options, static_cast<int>(intraThreads)),
                     "set intra-op threads")) {
        g_runtime.api->ReleaseSessionOptions(options);
        return 0;
    }
    checkStatus(env, g_runtime.api->SetSessionGraphOptimizationLevel(options, ORT_ENABLE_ALL),
                "set graph optimization");
    OrtSession* session = nullptr;
    OrtStatus* status = g_runtime.api->CreateSession(g_runtime.env, path.c_str(), options, &session);
    g_runtime.api->ReleaseSessionOptions(options);
    if (!checkStatus(env, status, "load model")) {
        return 0;
    }
    return static_cast<jlong>(reinterpret_cast<intptr_t>(session));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeInputNames(JNIEnv* env, jobject /*thiz*/, jlong handle) {
    return toStringArray(env, namesFor(env, handle, true));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeOutputNames(JNIEnv* env, jobject /*thiz*/, jlong handle) {
    return toStringArray(env, namesFor(env, handle, false));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeInputShapes(JNIEnv* env, jobject /*thiz*/, jlong handle) {
    return toShapeArray(env, shapesFor(env, handle, true));
}

extern "C" JNIEXPORT jobjectArray JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeOutputShapes(JNIEnv* env, jobject /*thiz*/, jlong handle) {
    return toShapeArray(env, shapesFor(env, handle, false));
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeRun(JNIEnv* env, jobject /*thiz*/, jlong handle,
                                                     jstring inputName, jfloatArray input,
                                                     jlongArray shape, jstring outputName) {
    OrtSession* session = sessionFrom(handle);
    if (session == nullptr) {
        throwIllegalState(env, "onnx session is closed");
        return nullptr;
    }
    std::string inputNameText = jstringToString(env, inputName);
    std::string outputNameText = jstringToString(env, outputName);
    if (inputNameText.empty() || outputNameText.empty()) {
        throwIllegalState(env, "input and output names are required");
        return nullptr;
    }
    const jsize dimensionCount = env->GetArrayLength(shape);
    jlong* dimensionValues = env->GetLongArrayElements(shape, nullptr);
    if (dimensionValues == nullptr) {
        throwIllegalState(env, "cannot read the input shape");
        return nullptr;
    }
    std::vector<int64_t> dimensions(static_cast<size_t>(dimensionCount));
    size_t expectedElements = 1;
    bool shapeValid = dimensionCount > 0;
    for (jsize index = 0; index < dimensionCount; index++) {
        if (dimensionValues[index] <= 0) {
            shapeValid = false;
            break;
        }
        dimensions[static_cast<size_t>(index)] = dimensionValues[index];
        expectedElements *= static_cast<size_t>(dimensionValues[index]);
    }
    env->ReleaseLongArrayElements(shape, dimensionValues, JNI_ABORT);
    if (!shapeValid) {
        throwIllegalState(env, "every input dimension must be positive");
        return nullptr;
    }
    const jsize inputLength = env->GetArrayLength(input);
    if (expectedElements != static_cast<size_t>(inputLength)) {
        throwIllegalState(env, "input data does not match the shape: expected " +
                                   std::to_string(expectedElements) + " floats but got " +
                                   std::to_string(inputLength));
        return nullptr;
    }
    jfloat* inputData = env->GetFloatArrayElements(input, nullptr);
    if (inputData == nullptr) {
        throwIllegalState(env, "cannot read the input tensor");
        return nullptr;
    }
    OrtMemoryInfo* memoryInfo = nullptr;
    if (!checkStatus(env, g_runtime.api->CreateCpuMemoryInfo(OrtArenaAllocator, OrtMemTypeDefault, &memoryInfo),
                     "create cpu memory info")) {
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    OrtValue* inputTensor = nullptr;
    OrtStatus* status = g_runtime.api->CreateTensorWithDataAsOrtValue(
        memoryInfo, inputData, static_cast<size_t>(inputLength) * sizeof(float), dimensions.data(),
        dimensions.size(), ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT, &inputTensor);
    if (!checkStatus(env, status, "create input tensor")) {
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    const char* inputNames[] = {inputNameText.c_str()};
    const char* outputNames[] = {outputNameText.c_str()};
    const OrtValue* inputs[] = {inputTensor};
    OrtValue* outputs[] = {nullptr};
    status = g_runtime.api->Run(session, nullptr, inputNames, inputs, 1, outputNames, 1, outputs);
    if (!checkStatus(env, status, "run model")) {
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    OrtValue* output = outputs[0];
    int isTensor = 0;
    if (!checkStatus(env, g_runtime.api->IsTensor(output, &isTensor), "inspect output")) {
        g_runtime.api->ReleaseValue(output);
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    if (isTensor == 0) {
        throwIllegalState(env, "onnx output is not a tensor");
        g_runtime.api->ReleaseValue(output);
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    OrtTensorTypeAndShapeInfo* outputInfo = nullptr;
    if (!checkStatus(env, g_runtime.api->GetTensorTypeAndShape(output, &outputInfo), "output type")) {
        g_runtime.api->ReleaseValue(output);
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    ONNXTensorElementDataType elementType = ONNX_TENSOR_ELEMENT_DATA_TYPE_UNDEFINED;
    size_t outputCount = 0;
    bool outputOk =
        checkStatus(env, g_runtime.api->GetTensorElementType(outputInfo, &elementType), "output element type") &&
        checkStatus(env, g_runtime.api->GetTensorShapeElementCount(outputInfo, &outputCount), "output size");
    if (!outputOk) {
        g_runtime.api->ReleaseTensorTypeAndShapeInfo(outputInfo);
        g_runtime.api->ReleaseValue(output);
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    if (elementType != ONNX_TENSOR_ELEMENT_DATA_TYPE_FLOAT) {
        throwIllegalState(env, "onnx output is not a float tensor");
        g_runtime.api->ReleaseTensorTypeAndShapeInfo(outputInfo);
        g_runtime.api->ReleaseValue(output);
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    void* outputData = nullptr;
    if (!checkStatus(env, g_runtime.api->GetTensorMutableData(output, &outputData), "output data")) {
        g_runtime.api->ReleaseTensorTypeAndShapeInfo(outputInfo);
        g_runtime.api->ReleaseValue(output);
        g_runtime.api->ReleaseValue(inputTensor);
        g_runtime.api->ReleaseMemoryInfo(memoryInfo);
        env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
        return nullptr;
    }
    jfloatArray result = env->NewFloatArray(static_cast<jsize>(outputCount));
    if (result != nullptr && outputCount > 0) {
        env->SetFloatArrayRegion(result, 0, static_cast<jsize>(outputCount),
                                 static_cast<const jfloat*>(outputData));
    }
    g_runtime.api->ReleaseTensorTypeAndShapeInfo(outputInfo);
    g_runtime.api->ReleaseValue(output);
    g_runtime.api->ReleaseValue(inputTensor);
    g_runtime.api->ReleaseMemoryInfo(memoryInfo);
    env->ReleaseFloatArrayElements(input, inputData, JNI_ABORT);
    return result;
}

extern "C" JNIEXPORT void JNICALL
Java_app_sirrak_engine_ocr_onnx_OnnxNative_nativeCloseSession(JNIEnv* env, jobject /*thiz*/, jlong handle) {
    OrtSession* session = sessionFrom(handle);
    if (session == nullptr) {
        return;
    }
    if (g_runtime.api == nullptr) {
        throwIllegalState(env, "onnxruntime is not initialised");
        return;
    }
    g_runtime.api->ReleaseSession(session);
}
