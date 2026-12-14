#include "ArticleFetcher.h"

#include <algorithm>

#include <QFutureWatcher>
#include <QNetworkReply>
#include <QNetworkRequest>
#include <QtConcurrent/QtConcurrentRun>

#include "ArticleExtractor.h"
#include "ExternalReadability.h"

ArticleFetcher::ArticleFetcher(QObject *parent)
    : QObject(parent)
{
}

void ArticleFetcher::fetch(const QUrl &url)
{
    QNetworkRequest request(url);
    request.setHeader(QNetworkRequest::UserAgentHeader, QStringLiteral("Mozilla/5.0 (compatible; RsvpReader/1.0)"));
    // Without this, a server that accepts the connection but never completes
    // the response (stalled, or a hung captive-portal redirect) leaves
    // `finished` never firing -- the app waits forever with no feedback.
    request.setTransferTimeout(30000);

    QNetworkReply *reply = m_manager.get(request);
    // Stop an oversized download early; nothing is read before `finished`, so
    // bytesAvailable() is everything received so far.
    connect(reply, &QNetworkReply::downloadProgress, this, [this, reply](qint64 received, qint64 total) {
        if (std::max({received, total, reply->bytesAvailable()}) > m_maxResponseBytes) {
            reply->setProperty("tooLarge", true);
            reply->abort();
        }
    });
    connect(reply, &QNetworkReply::finished, this, [this, reply, url]() {
        reply->deleteLater();
        if (reply->property("tooLarge").toBool() || reply->bytesAvailable() > m_maxResponseBytes) {
            emit failed(tr("That page is too large to open."));
            return;
        }
        if (reply->error() != QNetworkReply::NoError) {
            emit failed(reply->errorString());
            return;
        }
        const QString html = QString::fromUtf8(reply->readAll());
        const bool useExternal = m_useExternalReadability;

        // ExternalReadability::run() shells out to go-readability and blocks
        // (QProcess::waitForStarted/waitForFinished, up to two sequential 10s
        // timeouts) -- run it off the GUI thread so a slow/hung subprocess
        // freezes a QtConcurrent worker instead of the whole app. Neither it
        // nor ArticleExtractor::extract() touches any GUI/QML state, so both
        // are safe to run here. QFutureWatcher, constructed on (and parented
        // to) this GUI-thread object, marshals `finished` back to the GUI
        // thread regardless of which thread the future completes on.
        auto *watcher = new QFutureWatcher<ExtractedArticle>(this);
        connect(watcher, &QFutureWatcher<ExtractedArticle>::finished, this, [this, watcher, url]() {
            const ExtractedArticle article = watcher->result();
            watcher->deleteLater();
            emit succeeded(article.title, article.text, url);
        });
        watcher->setFuture(QtConcurrent::run([html, useExternal]() -> ExtractedArticle {
            if (useExternal) {
                if (const auto external = ExternalReadability::run(html)) {
                    return *external;
                }
            }
            return ArticleExtractor::extract(html);
        }));
    });
}
