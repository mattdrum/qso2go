#ifndef QSO2GO_FT8_MESSAGE_FILTER_H
#define QSO2GO_FT8_MESSAGE_FILTER_H

#ifdef __cplusplus
extern "C" {
#endif

int qso2go_ft8_message_plausible(const char* text);

#ifdef __cplusplus
}

// The decoder can distinguish packed messages from short free text.
bool qso2go_ft8_structured_message_plausible(const char* text);
#endif

#endif
