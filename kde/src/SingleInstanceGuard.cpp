#include "SingleInstanceGuard.h"

#include <QLocalSocket>

SingleInstanceGuard::SingleInstanceGuard(const QString &key, QObject *parent)
    : QObject(parent)
    , m_key(key)
{
    connect(&m_server, &QLocalServer::newConnection, this, &SingleInstanceGuard::handleNewConnection);
}

bool SingleInstanceGuard::tryBecomePrimary(const QString &messageForRunningInstance)
{
    QLocalSocket probe;
    probe.connectToServer(m_key);
    if (probe.waitForConnected(200)) {
        if (!messageForRunningInstance.isEmpty()) {
            probe.write(messageForRunningInstance.toUtf8());
            probe.waitForBytesWritten(200);
        }
        probe.disconnectFromServer();
        return false;
    }

    QLocalServer::removeServer(m_key); // clean up a stale socket file left by a crash
    if (!m_server.listen(m_key)) {
        // Couldn't bind for some other reason; fail open rather than block startup.
        return true;
    }
    return true;
}

void SingleInstanceGuard::handleNewConnection()
{
    while (QLocalSocket *socket = m_server.nextPendingConnection()) {
        connect(socket, &QLocalSocket::readyRead, this, [this, socket]() {
            emit messageReceived(QString::fromUtf8(socket->readAll()));
        });
        connect(socket, &QLocalSocket::disconnected, socket, &QLocalSocket::deleteLater);
    }
}
