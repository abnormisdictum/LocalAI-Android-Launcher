#pragma once

#include <atomic>
#include <cstdio>
#include <functional>
#include <string>

#include "chat.h"
#include "llama-cpp.h"
#include "sampling.h"

// One AI model, read from a GGUF file. It answers one request at a time.
class Thinker {
public:
    explicit Thinker(FILE * file);

    // Answers a chat. The messages, the tools and the answer are JSON as in OpenAI's chat completions.
    // on_words hears the text so far each time there is more.
    std::string answer(const std::string & messages, const std::string & tools, const std::function<void(const std::string &)> & on_words);

    // Ends the answer being written. It may be called from any thread.
    void stop() { stopped = true; }

private:
    std::vector<llama_token> tokens_of(const std::string & prompt) const;
    void read(const std::vector<llama_token> & prompt);
    size_t keep_same_start(const std::vector<llama_token> & prompt);
    void take_in(const llama_token * tokens, int count);
    void fill_batch(const llama_token * tokens, int count);
    common_chat_msg write(common_chat_session & chat, const std::function<void(const std::string &)> & on_words);
    void check_wanted() const;

    llama_model_ptr model;
    llama_context_ptr context;
    llama_batch_ext_ptr batch;
    common_chat_templates_ptr templates;
    std::vector<llama_token> held; // what the context holds now
    std::atomic<bool> stopped{false};
};
