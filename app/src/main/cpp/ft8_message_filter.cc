#include "ft8_message_filter.h"

#include <algorithm>
#include <sstream>
#include <string>
#include <string_view>
#include <vector>

namespace {
using Text = std::string_view;

bool letter(char c) { return c >= 'A' && c <= 'Z'; }
bool digit(char c) { return c >= '0' && c <= '9'; }

bool letters(Text text)
{
    return !text.empty() && std::all_of(text.begin(), text.end(), letter);
}

bool digits(Text text)
{
    return !text.empty() && std::all_of(text.begin(), text.end(), digit);
}

bool callsign(Text text)
{
    if (text == "<...>")
        return true;
    if (!text.empty() && text.front() == '<' && text.back() == '>') {
        text.remove_prefix(1);
        text.remove_suffix(1);
    }
    bool has_base = false;
    for (;;) {
        const auto slash = text.find('/');
        const Text part = text.substr(0, slash);
        if (part.empty() || !std::all_of(part.begin(), part.end(),
                                         [](char c) { return letter(c) || digit(c); }))
            return false;
        if (part.size() >= 3 && digits(part.substr(0, 3)))
            return false;
        // A base call contains a letter in its prefix, before the last digit.
        // Other slash components may be all letters or all digits.
        const auto last_digit = part.find_last_of("0123456789");
        if (part.size() >= 3 && last_digit != Text::npos &&
            std::any_of(part.begin(), part.begin() + last_digit, letter))
            has_base = true;
        if (slash == Text::npos)
            return has_base;
        text.remove_prefix(slash + 1);
    }
}

bool grid(Text text)
{
    return (text.size() == 4 || text.size() == 6) &&
        text[0] >= 'A' && text[0] <= 'R' && text[1] >= 'A' && text[1] <= 'R' &&
        digits(text.substr(2, 2)) &&
        (text.size() == 4 ||
         (text[4] >= 'A' && text[4] <= 'X' && text[5] >= 'A' && text[5] <= 'X'));
}

bool report(Text text)
{
    if (!text.empty() && text.front() == 'R')
        text.remove_prefix(1);
    return text.size() == 3 && (text.front() == '+' || text.front() == '-') &&
        digits(text.substr(1));
}

bool valid_exchange(const std::vector<std::string>& words, size_t first)
{
    const size_t left = words.size() - first;
    if (left == 0)
        return true;
    const Text head = words[first];
    if (left == 1)
        return grid(head) || report(head) || head == "RRR" || head == "RR73" || head == "73";
    if (left == 2 && head == "R" && grid(words[first + 1]))
        return true;

    const size_t value = first + (head == "R");
    if (words.size() - value != 2)
        return false;
    const Text number = words[value];
    const Text end = words[value + 1];
    // RTTY Roundup, Field Day, and the EU VHF contest exchange.
    return (number.size() == 3 && number[0] == '5' && number[2] == '9' &&
            digit(number[1]) && ((end.size() == 4 && digits(end)) ||
                                  (end.size() >= 2 && end.size() <= 3 && letters(end)))) ||
           (number.size() >= 2 && number.size() <= 3 && number.back() >= 'A' &&
            number.back() <= 'H' && digits(number.substr(0, number.size() - 1)) &&
            end.size() >= 2 && end.size() <= 3 && letters(end)) ||
           (number.size() == 6 && digits(number) && grid(end));
}
} // namespace

bool qso2go_ft8_structured_message_plausible(const char* text)
{
    std::istringstream input(text);
    std::vector<std::string> words;
    for (std::string word; input >> word;)
        words.push_back(word);
    if (words.size() < 2)
        return false;

    size_t first = words.front() == "TU;" ? 1 : 0;
    if (words[first] == "CQ" && words.size() > first + 2) {
        const Text modifier = words[first + 1];
        if ((modifier.size() <= 4 && letters(modifier)) ||
            (modifier.size() <= 3 && digits(modifier)))
            ++first;
    }
    if (words.size() < first + 2)
        return false;
    const Text callee = words[first];
    if (!callsign(callee) && callee != "CQ" && callee != "DE" && callee != "QRZ" &&
        !(first > 0 && words[first - 1] == "CQ"))
        return false;
    // Fox/Hound can address one station and call another in a single message.
    if (words.size() == first + 5 && words[first + 1] == "RR73;")
        return callsign(words[first + 2]) && callsign(words[first + 3]) && report(words[first + 4]);
    return callsign(words[first + 1]) && valid_exchange(words, first + 2);
}

extern "C" int qso2go_ft8_message_plausible(const char* text)
{
    if (!text)
        return 0;
    Text message(text);
    const auto start = message.find_first_not_of(' ');
    if (start == Text::npos)
        return 0;
    message = message.substr(start, message.find_last_not_of(' ') - start + 1);
    // Without the type bits, short strings in the free-text alphabet are
    // ambiguous. Accept them even if they resemble an incomplete exchange.
    if (message.size() <= 13 &&
        message.find_first_not_of(" 0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ+-./?") == Text::npos)
        return 1;
    if (message.size() == 18 && message.find_first_not_of("0123456789ABCDEF") == Text::npos)
        return 1;
    return qso2go_ft8_structured_message_plausible(text);
}
