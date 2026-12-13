// SPDX-License-Identifier: Apache-2.0
// CPU only. This library is loaded exclusively in the private :inference process.
#include <jni.h>
#include <unistd.h>
#include <cstdio>
#include <cstring>
#include <llama.h>
#include <sys/resource.h>
#include <algorithm>
#include <atomic>
#include <chrono>
#include <limits>
#include <memory>
#include <string>
#include <vector>

namespace {
using Clock = std::chrono::steady_clock;
std::atomic<bool> cancelled{false};
struct Guard {
    Clock::time_point started = Clock::now(), last = started;
    int failure = 0;
    long peak = 0;
    bool check(bool force = false) {
        if (cancelled.load()) failure = 1;
        if (failure) return true;
        const auto now = Clock::now();
        if (!force && now - last < std::chrono::milliseconds(10)) return false;
        last = now;
        rusage r{};
        if (getrusage(RUSAGE_SELF, &r) || r.ru_maxrss <= 0) failure = 2;
        peak = std::max(peak, r.ru_maxrss);
        // Linux reports high water RSS in KiB. Reserve 128 MiB below 5 GiB.
        if (peak >= 4992L * 1024) failure = 2;
        if (now - started > std::chrono::seconds(150)) failure = 3;
        return failure != 0;
    }
};
bool interrupted(void *data) { return static_cast<Guard *>(data)->check(); }
bool progress(float, void *data) { return !interrupted(data); }
struct Backend {
    Backend() {
        llama_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
        llama_backend_init();
    }
    ~Backend() { llama_backend_free(); }
};
struct ReadFile {
    FILE *stream=nullptr;
    explicit ReadFile(int fd) {
        if (fd<0) return;
        int copy=dup(fd);
        if (copy<0) return;
        if (lseek(copy,0,SEEK_SET)<0 || !(stream=fdopen(copy,"rb"))) close(copy);
    }
    ~ReadFile(){if(stream) fclose(stream);}
};
// The template belongs to the selected model, never to the previous chat.
static bool render(const llama_model *model, const std::string &wire, int style, std::string &out) {
    std::vector<std::string> texts;
    for(size_t i=0;i<wire.size();) {
        size_t end=wire.find('\0',i);
        if(end==std::string::npos)end=wire.size();
        texts.emplace_back(wire.substr(i,end-i));i=end+1;
    }
    if(texts.empty() || texts.size()%2!=1 || texts.size()>9) return false;
    if(style==5) {out=texts.back();return true;}
    std::vector<llama_chat_message> messages;
    for(size_t i=0;i<texts.size();i++) messages.push_back({i%2?"assistant":"user",texts[i].c_str()});
    const char *choices[]={nullptr,"chatml","llama3","gemma","mistral-v3"};
    const char *tmpl=style>0 && style<5 ? choices[style]:llama_model_chat_template(model,nullptr);
    char arch[96]={};
    llama_model_meta_val_str(model,"general.architecture",arch,sizeof(arch));
    if(style==0 && !strncmp(arch,"gemma4",6)) {
        for(size_t i=0;i<texts.size();i++)
            out+=std::string("<|turn>")+(i%2?"model":"user")+"\n"+texts[i]+"<turn|>\n";
        out+="<|turn>model\n";return true;
    }
    if(!tmpl || !*tmpl) {
        if(!strncmp(arch,"qwen",4)) tmpl="chatml";
        else if(!strncmp(arch,"gemma",5)) tmpl="gemma";
        else return false;
    }
    std::vector<char> buf(128*1024);
    int len=llama_chat_apply_template(tmpl,messages.data(),messages.size(),true,buf.data(),buf.size());
    if(len<=0 || size_t(len)>=buf.size())return false;
    out.assign(buf.data(),len);
    return true;
}
struct Request {
    Guard guard;
    std::string answer;
    int count = 0;
    int run(int fd,int lora,const std::string &wire,int limit,int context,int threads,int style) {
        if (fd<0 || context<512 || context>8192 || threads<1 || threads>8 || wire.size()>65536) return 4;
        ReadFile file(fd), adapterFile(lora);
        if (!file.stream || (lora>=0 && !adapterFile.stream)) return 13;
        std::string prompt;
        if (wire.empty() || limit < 1 || limit > 768) return 4;
        Backend backend;
        auto mp = llama_model_default_params();
        mp.n_gpu_layers = 0;
        mp.load_mode = LLAMA_LOAD_MODE_MMAP;
        mp.lazy_mode = LLAMA_LAZY_MODE_ON;
        mp.progress_callback = progress;
        mp.progress_callback_user_data = &guard;
        if (guard.check(true)) return guard.failure;
        std::unique_ptr<llama_model, decltype(&llama_model_free)> model(
            llama_model_load_from_file_ptr(file.stream, mp), llama_model_free);
        if (!model || guard.check(true)) return 5;
        const llama_vocab *vocab = llama_model_get_vocab(model.get());
        if (!vocab) return 5;
        if (!render(model.get(), wire, style, prompt)) return 12;
        std::vector<llama_token> ids(context);
        int n = llama_tokenize(vocab, prompt.data(), int(prompt.size()), ids.data(), int(ids.size()), true, true);
        if (n <= 0 || n + limit > context) return 4;
        auto cp = llama_context_default_params();
        cp.n_ctx = context;
        cp.n_batch = cp.n_ubatch = 64;
        cp.n_threads = cp.n_threads_batch = threads;
        cp.flash_attn_type = LLAMA_FLASH_ATTN_TYPE_ENABLED;
        cp.type_k = GGML_TYPE_Q8_0;
        cp.type_v = GGML_TYPE_F16;
        cp.abort_callback = interrupted;
        cp.abort_callback_data = &guard;
        std::unique_ptr<llama_context, decltype(&llama_free)> ctx(
            llama_init_from_model(model.get(), cp), llama_free);
        if (!ctx || guard.check(true)) return 6;
        if (lora>=0) {
            // The model owns this adapter and releases it after the context.
            auto *adapter = llama_adapter_lora_init_from_file_ptr(model.get(), adapterFile.stream);
            float scale = 1.f;
            if (!adapter || llama_set_adapters_lora(ctx.get(), &adapter, 1, &scale)) return 7;
        }
        std::unique_ptr<llama_batch_ext, decltype(&llama_batch_ext_free)> batch(
            llama_batch_ext_init(ctx.get()), llama_batch_ext_free);
        if (!batch) return 8;
        llama_pos pos = 0;
        auto decode = [&](llama_token *ptr, int size) {
            if (guard.check(true)) return false;
            llama_batch_ext_clear(batch.get());
            for (int i = 0; i < size; ++i) {
                const int idx = llama_batch_ext_add_token(batch.get(), 0, ptr[i]);
                if (idx < 0 || !llama_batch_ext_set_pos(batch.get(), idx, &pos) ||
                    !llama_batch_ext_set_output_logits(batch.get(), idx, i == size - 1)) return false;
                ++pos;
            }
            return llama_process(ctx.get(), LLAMA_PROCESS_TYPE_DECODE, batch.get()) == 0;
        };
        for (int i = 0; i < n; i += 64) {
            if (!decode(ids.data() + i, std::min(n-i, 64))) return 8;
        }
        std::unique_ptr<llama_sampler, decltype(&llama_sampler_free)> sampler(
            llama_sampler_init_greedy(), llama_sampler_free);
        if (!sampler) return 8;
        while (count < limit) {
            if (guard.check(true)) return guard.failure;
            auto id = llama_sampler_sample(sampler.get(), ctx.get(), -1);
            if (id == LLAMA_TOKEN_NULL) return 8;
            if (llama_vocab_is_eog(vocab, id)) return 0;
            char buf[1024];
            int len = llama_token_to_piece(vocab, id, buf, sizeof(buf), 0, true);
            if (len < 0 || answer.size() + size_t(len) > 65536) return 9;
            answer.append(buf, len);
            ++count;
            auto stop = answer.find("<turn|>");
            if (stop != std::string::npos) { answer.resize(stop); return 0; }
            if (count < limit && !decode(&id, 1)) return 8;
        }
        return 10; // partial, budget exhausted
    }
};
}
extern "C" JNIEXPORT void JNICALL
Java_com_alesssz_gqwen_InferenceService_stopNative(JNIEnv *, jclass) { cancelled.store(true); }

extern "C" JNIEXPORT jbyteArray JNICALL
Java_com_alesssz_gqwen_InferenceService_generate(JNIEnv *env, jclass, jint fd, jint lora, jbyteArray input, jint budget, jint context, jint threads, jint style, jintArray metrics) {
    Request r;
    int status = 8;
    try {
        if (!input || !metrics) return nullptr;
        std::string prompt(env->GetArrayLength(input), 0);
        env->GetByteArrayRegion(input, 0, prompt.size(), reinterpret_cast<jbyte *>(prompt.data()));
        status = r.run(fd,lora,prompt,budget,context,threads,style);
    } catch (...) { status = 8; }
    r.guard.check(true);
    if (r.guard.failure) status = r.guard.failure;
    jint data[] = {status, r.count, jint(r.guard.peak / 1024)};
    env->SetIntArrayRegion(metrics, 0, 3, data);
    if (status != 0 && status != 10) return nullptr;
    auto bytes = env->NewByteArray(r.answer.size());
    if (bytes) env->SetByteArrayRegion(bytes, 0, r.answer.size(), reinterpret_cast<const jbyte *>(r.answer.data()));
    return bytes;
}
