#include <jni.h>
#include <llama.h>
#include <cstdio>
#include <cstring>
#include <fcntl.h>
#include <sys/stat.h>
#include <unistd.h>

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <limits>
#include <memory>
#include <mutex>
#include <stdexcept>
#include <string>
#include <vector>

namespace {
constexpr int API = 1;
constexpr int CONTEXT = 1536, MAX_OUTPUT = 192, BATCH = 128;

class Error final : public std::runtime_error {
public:
    using std::runtime_error::runtime_error;
};

struct Session {
    std::atomic<int64_t> cancelled{0};
    std::unique_ptr<FILE, decltype(&fclose)> model_file{nullptr, fclose};
    std::unique_ptr<llama_model, decltype(&llama_model_free)> model{nullptr, llama_model_free};
    struct stat identity{};
    bool stop(int64_t ticket) const { return cancelled.load(std::memory_order_relaxed) >= ticket; }
};

struct Run {
    Session &session;
    int64_t ticket;
};

bool abort_decode(void *raw) {
    const auto &run = *static_cast<Run *>(raw);
    return run.session.stop(run.ticket);
}

bool allow_load(float, void *raw) {
    return !abort_decode(raw);
}

void quiet_log(ggml_log_level, const char *, void *) {}

std::string from_bytes(JNIEnv *env, jbyteArray bytes, int maximum) {
    if (!bytes) throw Error("missing input");
    const jsize len = env->GetArrayLength(bytes);
    if (len <= 0 || len > maximum) throw Error("invalid input size");
    std::string result(static_cast<size_t>(len), '\0');
    env->GetByteArrayRegion(bytes, 0, len, reinterpret_cast<jbyte *>(result.data()));
    if (env->ExceptionCheck() || result.find('\0') != std::string::npos)
        throw Error("invalid UTF-8 input");
    return result;
}

jbyteArray to_bytes(JNIEnv *env, const std::string &value) {
    auto bytes = env->NewByteArray(static_cast<jsize>(value.size()));
    if (bytes && !value.empty())
        env->SetByteArrayRegion(bytes, 0, static_cast<jsize>(value.size()),
                                reinterpret_cast<const jbyte *>(value.data()));
    return bytes;
}

void fail(JNIEnv *env, const char *message) {
    if (env->ExceptionCheck()) return;
    if (auto type = env->FindClass("java/io/IOException")) env->ThrowNew(type, message);
}

void decode(llama_context *context, llama_batch_ext *batch,
            const llama_token *tokens, int count, int base) {
    llama_batch_ext_clear(batch);
    for (int i = 0; i < count; i++) {
        int idx = llama_batch_ext_add_token(batch, 0, tokens[i]);
        if (idx < 0) throw Error("token batch rejected");
        const llama_pos pos = base + i;
        llama_batch_ext_set_pos(batch, idx, &pos);
    }
    llama_batch_ext_set_output_logits(batch, count - 1, true);
    if (llama_process(context, LLAMA_PROCESS_TYPE_DECODE, batch) != 0)
        throw Error("local inference failed");
}

// Models are immutable once downloaded; a reinstall atomically publishes a new inode.
bool same_file(const struct stat &a, const struct stat &b) {
    return a.st_dev == b.st_dev && a.st_ino == b.st_ino && a.st_size == b.st_size
        && a.st_mtim.tv_sec == b.st_mtim.tv_sec && a.st_mtim.tv_nsec == b.st_mtim.tv_nsec;
}

struct stat checked_file(int fd, int64_t expected) {
    struct stat info{};
    const int flags = fcntl(fd, F_GETFL);
    char magic[4];
    if (expected < 24 || expected > 4'000'000'000LL || flags == -1
            || (flags & O_ACCMODE) != O_RDONLY || fstat(fd, &info) == -1
            || !S_ISREG(info.st_mode) || info.st_size != expected
            || pread(fd, magic, sizeof(magic), 0) != sizeof(magic)
            || std::memcmp(magic, "GGUF", sizeof(magic)) != 0) {
        throw Error("invalid shared model descriptor");
    }
    return info;
}

std::string generate(Session &session, int64_t ticket, int fd, int64_t expected,
                     const std::string &prompt, int threads) {
    if (session.stop(ticket)) return {};
    const auto info = checked_file(fd, expected);
    Run run{session, ticket};
    if (!session.model || !same_file(session.identity, info)) {
        session.model.reset();
        session.model_file.reset();
        const int duplicate = fcntl(fd, F_DUPFD_CLOEXEC, 0);
        if (duplicate == -1) throw Error("could not duplicate shared descriptor");
        std::unique_ptr<FILE, decltype(&fclose)> file(fdopen(duplicate, "rb"), fclose);
        if (!file) {
            close(duplicate);
            throw Error("could not open shared descriptor");
        }
        if (fseeko(file.get(), 0, SEEK_SET) != 0) throw Error("could not seek model");
        auto params = llama_model_default_params();
        params.n_gpu_layers = 0;
        params.load_mode = LLAMA_LOAD_MODE_MMAP;
        params.progress_callback = allow_load;
        params.progress_callback_user_data = &run;
        // b13032 borrows FILE*; no re-open by pathname and no disk copy.
        session.model.reset(llama_model_load_from_file_ptr(file.get(), params));
        if (!session.model) {
            if (session.stop(ticket)) return {};
            throw Error("verified shared model is not loadable");
        }
        session.model_file = std::move(file);
        session.identity = info;
    }
    if (session.stop(ticket)) return {};
    const auto vocab = llama_model_get_vocab(session.model.get());
    int required = -llama_tokenize(vocab, prompt.data(), prompt.size(), nullptr, 0, true, true);
    if (required <= 0 || required > CONTEXT - MAX_OUTPUT - 16)
        throw Error("prompt is too long");
    std::vector<llama_token> tokens(required);
    const int got = llama_tokenize(vocab, prompt.data(), prompt.size(), tokens.data(),
                                  static_cast<int>(tokens.size()), true, true);
    if (got != required) throw Error("tokenization failed");

    auto params = llama_context_default_params();
    params.n_ctx = CONTEXT;
    params.n_batch = BATCH;
    params.n_ubatch = BATCH;
    params.n_threads = params.n_threads_batch = std::clamp(threads, 1, 4);
    params.no_perf = true;
    params.abort_callback = abort_decode;
    params.abort_callback_data = &run;
    auto context = std::unique_ptr<llama_context, decltype(&llama_free)>(
        llama_init_from_model(session.model.get(), params), llama_free);
    if (!context) throw Error("could not allocate inference context");
    auto batch = std::unique_ptr<llama_batch_ext, decltype(&llama_batch_ext_free)>(
        llama_batch_ext_init(context.get()), llama_batch_ext_free);
    auto sampler = std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)>(
        llama_sampler_init_greedy(), llama_sampler_free);
    if (!batch || !sampler) throw Error("could not initialize inference");

    std::string answer;
    bool complete = false;
    try {
        for (int pos = 0; pos < got; pos += BATCH) {
            if (session.stop(ticket)) return {};
            decode(context.get(), batch.get(), tokens.data() + pos, std::min(BATCH, got - pos), pos);
        }
        for (int i = 0; i < MAX_OUTPUT; i++) {
            if (session.stop(ticket)) return {};
            const llama_token next = llama_sampler_sample(sampler.get(), context.get(), -1);
            if (llama_vocab_is_eog(vocab, next)) { complete = true; break; }
            char small[256];
            int size = llama_token_to_piece(vocab, next, small, sizeof(small), 0, false);
            if (size >= 0) {
                answer.append(small, static_cast<size_t>(size));
            } else {
                if (size < -16384) throw Error("oversize token");
                std::string buffer(static_cast<size_t>(-size), '\0');
                size = llama_token_to_piece(vocab, next, buffer.data(), buffer.size(), 0, false);
                if (size < 0) throw Error("invalid generated piece");
                answer.append(buffer.data(), static_cast<size_t>(size));
            }
            if (i + 1 < MAX_OUTPUT)
                decode(context.get(), batch.get(), &next, 1, got + i);
        }
    } catch (const Error &) {
        if (session.stop(ticket)) return {};
        throw;
    }
    if (session.stop(ticket)) return {};
    if (!complete) throw Error("local model did not finish within output budget");
    return answer;
}
}

#define EVA_JNI(name) Java_ru_nanospora_fairykeyboard_SharedLlmNative_##name
extern "C" JNIEXPORT jint JNICALL EVA_JNI(nativeApi)(JNIEnv *, jclass) { return API; }
extern "C" JNIEXPORT jlong JNICALL EVA_JNI(nativeCreate)(JNIEnv *env, jclass) {
    try {
        static std::once_flag once;
        std::call_once(once, [] { llama_log_set(quiet_log, nullptr); llama_backend_init(); });
        return reinterpret_cast<jlong>(new Session);
    } catch (...) {
        fail(env, "could not initialize local engine"); return 0;
    }
}
extern "C" JNIEXPORT void JNICALL EVA_JNI(nativeCancel)(JNIEnv *, jclass, jlong handle, jlong ticket) {
    auto *session = reinterpret_cast<Session *>(handle);
    if (!session) return;
    int64_t previous = session->cancelled.load(std::memory_order_relaxed);
    while (previous < ticket && !session->cancelled.compare_exchange_weak(
           previous, ticket, std::memory_order_relaxed)) {}
}
extern "C" JNIEXPORT void JNICALL EVA_JNI(nativeClose)(JNIEnv *, jclass, jlong handle) {
    delete reinterpret_cast<Session *>(handle);
}
extern "C" JNIEXPORT jbyteArray JNICALL EVA_JNI(nativeAnswer)(JNIEnv *env, jclass, jlong handle,
                                                 jlong ticket, jint fd, jlong bytes, jbyteArray prompt,
                                                 jint threads) {
    try {
        auto *session = reinterpret_cast<Session *>(handle);
        if (!session || ticket <= 0) throw Error("local session unavailable");
        return to_bytes(env, generate(*session, ticket, fd, bytes,
                                      from_bytes(env, prompt, 16384), threads));
    } catch (const Error &error) {
        fail(env, error.what()); return nullptr;
    } catch (...) {
        fail(env, "local engine rejected the request"); return nullptr;
    }
}
