#include "ArticleFetcher.h"

#include <QNetworkReply>
#include <QNetworkRequest>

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

    QNetworkReply *reply = m_manager.get(request);
    connect(reply, &QNetworkReply::finished, this, [this, reply, url]() {
        reply->deleteLater();
        if (reply->error() != QNetworkReply::NoError) {
            emit failed(reply->errorString());
            return;
        }
        const QString html = QString::fromUtf8(reply->readAll());

        if (m_useExternalReadability) {
            if (const auto external = ExternalReadability::run(html)) {
                emit succeeded(external->title, external->text, url);
                return;
            }
        }

        const ExtractedArticle article = ArticleExtractor::extract(html);
        emit succeeded(article.title, article.text, url);
    });
}
