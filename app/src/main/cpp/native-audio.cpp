#include <jni.h>
#include <string>
#include <vector>
#include <fstream>
#include <cstdint>
#include <cmath>
#include <algorithm>
#include <mutex>
#include <android/log.h>

#define LOG_TAG "NativeAudioEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
    struct WavWriterState {
        std::ofstream file;
        uint32_t dataBytesWritten = 0;
        int sampleRate = 16000;
        int channels = 1;
        bool isOpen = false;
        // Simple noise gate + high-pass filter state
        float prevInput = 0.0f;
        float prevOutput = 0.0f;
        std::mutex mtx;
    };

    WavWriterState gState;

    void writeWavHeader(std::ofstream& out, uint32_t sampleRate, uint16_t channels, uint32_t dataSize) {
        uint16_t bitsPerSample = 16;
        uint32_t byteRate = sampleRate * channels * (bitsPerSample / 8);
        uint16_t blockAlign = channels * (bitsPerSample / 8);
        uint32_t chunkSize = 36 + dataSize;

        out.seekp(0, std::ios::beg);
        out.write("RIFF", 4);
        out.write(reinterpret_cast<const char*>(&chunkSize), 4);
        out.write("WAVE", 4);
        out.write("fmt ", 4);
        uint32_t subchunk1Size = 16;
        uint16_t audioFormat = 1; // PCM
        out.write(reinterpret_cast<const char*>(&subchunk1Size), 4);
        out.write(reinterpret_cast<const char*>(&audioFormat), 2);
        out.write(reinterpret_cast<const char*>(&channels), 2);
        out.write(reinterpret_cast<const char*>(&sampleRate), 4);
        out.write(reinterpret_cast<const char*>(&byteRate), 4);
        out.write(reinterpret_cast<const char*>(&blockAlign), 2);
        out.write(reinterpret_cast<const char*>(&bitsPerSample), 2);
        out.write("data", 4);
        out.write(reinterpret_cast<const char*>(&dataSize), 4);
    }

    // Applies a light high-pass filter (removes low rumble) + soft noise gate + speech gain boost
    inline int16_t processSample(int16_t raw, float& prevIn, float& prevOut) {
        float x = static_cast<float>(raw);
        // First-order high-pass filter (~85Hz at 16kHz)
        constexpr float alpha = 0.965f;
        float y = alpha * (prevOut + x - prevIn);
        prevIn = x;
        prevOut = y;

        // Soft noise gate for hiss suppression
        if (std::fabs(y) < 120.0f) {
            y *= 0.25f;
        } else {
            // Mild voice clarity gain
            y *= 1.35f;
        }

        // Hard clamp to int16 range
        y = std::clamp(y, -32768.0f, 32767.0f);
        return static_cast<int16_t>(y);
    }
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_com_aboshehab_callrecorder_audio_NativeAudioEngine_nativeOpenWav(
        JNIEnv* env,
        jobject /* thiz */,
        jstring filePath,
        jint sampleRate,
        jint channels) {
    std::lock_guard<std::mutex> lock(gState.mtx);
    if (gState.isOpen) {
        writeWavHeader(gState.file, static_cast<uint32_t>(gState.sampleRate),
                       static_cast<uint16_t>(gState.channels), gState.dataBytesWritten);
        gState.file.close();
        gState.isOpen = false;
    }

    const char* pathChars = env->GetStringUTFChars(filePath, nullptr);
    if (pathChars == nullptr) {
        return JNI_FALSE;
    }
    std::string path(pathChars);
    env->ReleaseStringUTFChars(filePath, pathChars);

    gState.file.open(path, std::ios::binary | std::ios::trunc);
    if (!gState.file.is_open()) {
        LOGE("Failed to open WAV file for writing: %s", path.c_str());
        return JNI_FALSE;
    }

    gState.sampleRate = sampleRate > 0 ? sampleRate : 16000;
    gState.channels = channels > 0 ? channels : 1;
    gState.dataBytesWritten = 0;
    gState.prevInput = 0.0f;
    gState.prevOutput = 0.0f;

    // Write placeholder 44-byte header
    writeWavHeader(gState.file, static_cast<uint32_t>(gState.sampleRate),
                   static_cast<uint16_t>(gState.channels), 0);
    gState.isOpen = true;
    LOGI("Opened WAV file: %s (%d Hz, %d ch)", path.c_str(), gState.sampleRate, gState.channels);
    return JNI_TRUE;
}

extern "C"
JNIEXPORT jint JNICALL
Java_com_aboshehab_callrecorder_audio_NativeAudioEngine_nativeProcessAndWrite(
        JNIEnv* env,
        jobject /* thiz */,
        jshortArray pcmBuffer,
        jint sampleCount) {
    std::lock_guard<std::mutex> lock(gState.mtx);
    if (!gState.isOpen || pcmBuffer == nullptr || sampleCount <= 0) {
        return -1;
    }

    jsize length = env->GetArrayLength(pcmBuffer);
    jint count = std::min(sampleCount, static_cast<jint>(length));
    if (count <= 0) return 0;

    jshort* samples = env->GetShortArrayElements(pcmBuffer, nullptr);
    if (samples == nullptr) {
        return -1;
    }

    std::vector<int16_t> processed(static_cast<size_t>(count));
    for (jint i = 0; i < count; ++i) {
        processed[static_cast<size_t>(i)] = processSample(
            samples[i], gState.prevInput, gState.prevOutput
        );
    }

    env->ReleaseShortArrayElements(pcmBuffer, samples, JNI_ABORT);

    const std::streamsize bytesToWrite = static_cast<std::streamsize>(count * sizeof(int16_t));
    gState.file.write(reinterpret_cast<const char*>(processed.data()), bytesToWrite);
    gState.dataBytesWritten += static_cast<uint32_t>(bytesToWrite);
    return count;
}

extern "C"
JNIEXPORT jboolean JNICALL
Java_com_aboshehab_callrecorder_audio_NativeAudioEngine_nativeCloseWav(
        JNIEnv* /* env */,
        jobject /* thiz */) {
    std::lock_guard<std::mutex> lock(gState.mtx);
    if (!gState.isOpen) {
        return JNI_FALSE;
    }

    writeWavHeader(gState.file, static_cast<uint32_t>(gState.sampleRate),
                   static_cast<uint16_t>(gState.channels), gState.dataBytesWritten);
    gState.file.flush();
    gState.file.close();
    gState.isOpen = false;
    LOGI("Closed WAV file. Data bytes: %u", gState.dataBytesWritten);
    return JNI_TRUE;
}
