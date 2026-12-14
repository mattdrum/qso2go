#pragma once
// Qt stand-in for the JS8Call decode unit. Logging is off. The QObject
// thread wrapper is not used; DecodeMode is called directly.
#include <cstddef>

#define Q_OBJECT
#define Q_NAMESPACE
#define signals public
#define Q_SIGNALS public
#define slots
#define Q_SLOTS
#define emit
#define Q_EMIT
#define Q_UNUSED(x) (void)(x)
#define Q_DECL_UNUSED
#define QT_VERSION 0x060400
#define qCDebug(category) Qso2goDebugStream()
#define qCWarning(category) Qso2goDebugStream()
#define qCInfo(category) Qso2goDebugStream()
#define Q_DECLARE_LOGGING_CATEGORY(name)
#define Q_LOGGING_CATEGORY(name, string, level)

struct Qso2goDebugStream {
    Qso2goDebugStream &noquote() { return *this; }
    template <typename T>
    Qso2goDebugStream &operator<<(T const &) { return *this; }
};

class QThread {
  public:
    enum Priority { IdlePriority, LowestPriority, LowPriority, NormalPriority, HighPriority, HighestPriority, TimeCriticalPriority, InheritPriority };
    void start(Priority = InheritPriority) {}
    void quit() {}
    void wait() {}
    void started() {}
    void finished() {}
};

class QObject {
  public:
    explicit QObject(QObject *parent = nullptr) { (void)parent; }
    virtual ~QObject() = default;
    void moveToThread(QThread *) {}
    void deleteLater() {}
};

class QSemaphore {
  public:
    explicit QSemaphore(int n = 0) { (void)n; }
    void acquire() {}
    void release() {}
};

struct QLoggingCategory {
    bool isDebugEnabled() const { return false; }
    bool isWarningEnabled() const { return false; }
};

inline QLoggingCategory &decoder_js8() {
    static QLoggingCategory category;
    return category;
}

inline int qEnvironmentVariableIntValue(char const *, bool *ok = nullptr) {
    if (ok) *ok = false;
    return 0;
}

inline bool qEnvironmentVariableIsSet(char const *) { return false; }

#define connect(...) ((void)0)
