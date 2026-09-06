#pragma once

#include <QLocalServer>
#include <QObject>
#include <QString>

/**
 * A second launch (e.g. "Open With" on a file, or a plain CLI argument) forwards
 * its payload to the already-running instance over a local socket and should
 * exit, rather than opening a second window. Stands in for KDBusService/
 * DBus activation without requiring a KDE Frameworks dependency.
 */
class SingleInstanceGuard : public QObject
{
    Q_OBJECT
public:
    explicit SingleInstanceGuard(const QString &key, QObject *parent = nullptr);

    /** Returns true if this process is the primary instance. Returns false if
     *  another instance is already running -- in that case `messageForRunningInstance`
     *  has already been forwarded to it and this process should exit immediately. */
    bool tryBecomePrimary(const QString &messageForRunningInstance);

signals:
    void messageReceived(const QString &message);

private:
    void handleNewConnection();

    QString m_key;
    QLocalServer m_server;
};
