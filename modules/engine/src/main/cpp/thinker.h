#pragma once

#include <atomic>
#include <cstdio>
#include <functional>
#include <string>

#include "chat.h"
#include "llama-cpp.h"
#include "sampling.h"

// One AI model, read from a GGUF file. It answers one request at a time. Requests are numbered, each higher than the last.
class Thinker {
public:
    // Reads the model, for the request that needs it first.
    Thinker(FILE * file, int request);

    // Answers a chat. The messages, the tools and the answer are JSON as in OpenAI's chat completions.
    // on_words hears the text so far each time there is more.
    std::string answer(int request, const std::string & messages, const std::string & tools, const std::function<void(const std::string &)> & on_words);

    // Ends this request, whatever is being done for it: reading the model, the question, or writing. It may be called from any thread.
    static void stop(int request) { stopped = request; }

private:
    std::vector<llama_token> tokens_of(const std::string & prompt) const;
    void read(const std::vector<llama_token> & prompt);
    size_t keep_same_start(const std::vector<llama_token> & prompt);
    void take_in(const llama_token * tokens, int count);
    void fill_batch(const llama_token * tokens, int count);
    common_chat_msg write(common_chat_session & chat, const std::function<void(const std::string &)> & on_words);
    static bool wanted(int request) { return request > stopped; }
    static void check_wanted(int request);
    static llama_model * load(FILE * file, int request);

    llama_model_ptr model;
    llama_context_ptr context;
    llama_batch_ext_ptr batch;
    common_chat_templates_ptr templates;
    std::vector<llama_token> held; // what the context holds now
    int current; // the request being answered
    static std::atomic<int> stopped; // the last request that was ended
};
