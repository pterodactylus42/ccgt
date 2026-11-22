// https://github.com/google/oboe/blob/main/docs/FullGuide.md
// TODO - move data out of callback with atomic fifo

#include <oboe/Oboe.h>
#include <android/log.h>
#include "nativeaudioservice.h"

using namespace oboe;

static const char *TAG = "NativeAudioService";

// @see oboe apps fxlab DuplexEngine::openInStream
oboe::Result NativeAudioService::open() {
//    mDataCallback = std::make_shared<MyDataCallback>();
//    mErrorCallback = std::make_shared<MyErrorCallback>(this);

    // @see be.tarsos.dsp.io.android.AudioDispatcherFactory.fromDefaultMicrophone for stream settings
    AudioStreamBuilder builder;
    oboe::Result result = builder.setDirection(oboe::Direction::Input)
        //builder.setPerformanceMode(oboe::PerformanceMode::LowLatency);
//        ->setPerformanceMode(oboe::PerformanceMode::None)
//        ->setFormat(oboe::AudioFormat::I16)
//        ->setChannelCount(oboe::ChannelCount::Mono)
//        ->setInputPreset(oboe::InputPreset::Unprocessed)
//        ->setSharingMode(oboe::SharingMode::Shared)
        //    builder.setSampleRate(recordingFreq);
//            ->setAudioApi(oboe::AudioApi::OpenSLES)
            ->openStream(mStream);
    return result;
}

//AudioStream::requestStart runs asynchronous
oboe::Result NativeAudioService::start() {
    return mStream->requestStart();
}

oboe::Result NativeAudioService::stop() {
    return mStream->requestStop();
}

oboe::Result NativeAudioService::close() {
    return mStream->close();
}

void NativeAudioService::MyErrorCallback::onErrorAfterClose(oboe::AudioStream *oboeStream,
                                                            oboe::Result error) {
    __android_log_print(ANDROID_LOG_INFO, TAG,
                        "%s() - error = %s",
                        __func__,
                        oboe::convertToText(error)
    );

    if (mParent->open() == Result::OK) {
        mParent->start();
    }
}
