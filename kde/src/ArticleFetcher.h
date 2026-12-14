#pragma once

#include <QNetworkAccessManager>
#include <QObject>
#include <QUrl>

/**
 * Fetches a URL and runs the response through ArticleExtractor. Thin by
 * design. Emits plain QStrings (rather than the ExtractedArticle struct
 * directly) so the result is trivially usable from QML.
 */
class ArticleFetcher : public QObject
{
    Q_OBJECT
public:
    explicit ArticleFetcher(QObject *parent = nullptr);

    Q_INVOKABLE void fetch(const QUrl &url);

    /** When true (the default), fetch() runs the response through the bundled
     *  go-readability CLI first and only falls back to the in-tree heuristic
     *  ArticleExtractor if that fails. Wired to SettingsStore in main(). */
    void setUseExternalReadability(bool enabled) { m_useExternalReadability = enabled; }

    /** Responses larger than this are refused (20 MB by default). */
    void setMaxResponseBytes(qint64 bytes) { m_maxResponseBytes = bytes; }

signals:
    void succeeded(const QString &title, const QString &text, const QUrl &sourceUrl);
    void failed(const QString &errorMessage);

private:
    QNetworkAccessManager m_manager;
    bool m_useExternalReadability = true;
    qint64 m_maxResponseBytes = 20 * 1024 * 1024;
};
