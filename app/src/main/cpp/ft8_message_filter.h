#ifndef QRG_FT8_MESSAGE_FILTER_H
#define QRG_FT8_MESSAGE_FILTER_H

#ifdef __cplusplus
extern "C" {
#endif

int qrg_ft8_message_plausible(const char* text);

#ifdef __cplusplus
}

// The decoder can distinguish packed messages from short free text.
bool qrg_ft8_structured_message_plausible(const char* text);
#endif

#endif
