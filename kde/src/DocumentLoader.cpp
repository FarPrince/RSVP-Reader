#include "DocumentLoader.h"

#include <QFile>
#include <QFileInfo>
#include <QVariantMap>
#include <QVector>

#include "ArticleExtractor.h"
#include "ArticleFetcher.h"
#include "Chapter.h"
#include "DocumentExtractor.h"

namespace {
QVariantList chaptersToVariantList(const QVector<Chapter> &chapters)
{
    QVariantList out;
    out.reserve(chapters.size());
    for (const Chapter &chapter : chapters) {
        out.append(QVariantMap{
            {QStringLiteral("title"), chapter.title},
            {QStringLiteral("startWord"), chapter.startWord},
        });
    }
    return out;
}
} // namespace

DocumentLoader::DocumentLoader(ArticleFetcher *fetcher, QObject *parent)
    : QObject(parent)
    , m_fetcher(fetcher)
{
}

void DocumentLoader::open(const QString &input)
{
    const QString trimmed = input.trimmed();
    if (trimmed.isEmpty()) {
        emit failed(tr("Nothing to open."));
        return;
    }

    const QUrl asUrl = QUrl::fromUserInput(trimmed);
    const QString scheme = asUrl.scheme();
    if (scheme == QLatin1String("http") || scheme == QLatin1String("https")) {
        if (m_fetcher) {
            m_fetcher->fetch(asUrl);
        } else {
            emit failed(tr("No network fetcher available."));
        }
        return;
    }

    QString localPath = trimmed;
    if (asUrl.isLocalFile()) {
        localPath = asUrl.toLocalFile();
    }
    const QFileInfo info(localPath);
    if (info.exists() && info.isFile()) {
        openLocalFile(info.absoluteFilePath());
        return;
    }

    // Not a URL, not an existing file: read it as a raw block of text.
    emit succeeded(QString(), trimmed, QUrl(), {}, 0);
}

void DocumentLoader::openLocalFile(const QString &path)
{
    QFile file(path);
    if (!file.open(QIODevice::ReadOnly)) {
        emit failed(tr("Could not open %1: %2").arg(path, file.errorString()));
        return;
    }
    const QFileInfo info(path);
    const QString suffix = info.suffix().toLower();
    const bool archive = suffix == QLatin1String("epub") || suffix == QLatin1String("docx");
    const qint64 maxBytes = (archive ? 200 : 20) * 1024 * 1024;
    const QByteArray bytes = file.read(maxBytes + 1);
    file.close();
    if (bytes.size() > maxBytes) {
        emit failed(tr("%1 is too large to open.").arg(info.fileName()));
        return;
    }

    const QString fallbackTitle = info.completeBaseName();
    const QUrl sourceUrl = QUrl::fromLocalFile(path);

    if (suffix == QLatin1String("epub")) {
        QString error;
        QVector<Chapter> chapters;
        int startWordIndex = 0;
        if (const auto article = DocumentExtractor::extractEpub(bytes, &error, &chapters, &startWordIndex)) {
            emitArticle(article->title, article->text, fallbackTitle, sourceUrl,
                        chaptersToVariantList(chapters), startWordIndex);
        } else {
            emit failed(error.isEmpty() ? tr("Could not read EPUB.") : error);
        }
        return;
    }

    if (suffix == QLatin1String("docx")) {
        QString error;
        if (const auto article = DocumentExtractor::extractDocx(bytes, &error)) {
            emitArticle(article->title, article->text, fallbackTitle, sourceUrl);
        } else {
            emit failed(error.isEmpty() ? tr("Could not read DOCX.") : error);
        }
        return;
    }

    if (suffix == QLatin1String("html") || suffix == QLatin1String("htm")) {
        const ExtractedArticle article = ArticleExtractor::extract(QString::fromUtf8(bytes));
        emitArticle(article.title, article.text, fallbackTitle, sourceUrl);
        return;
    }

    // .txt, .md, or anything else: treat the bytes as UTF-8 text.
    emit succeeded(fallbackTitle, QString::fromUtf8(bytes), sourceUrl, {}, 0);
}

void DocumentLoader::emitArticle(const QString &title, const QString &text,
                                 const QString &fallbackTitle, const QUrl &sourceUrl,
                                 const QVariantList &chapters, int startWordIndex)
{
    if (text.trimmed().isEmpty()) {
        emit failed(tr("No readable text in %1.").arg(fallbackTitle));
        return;
    }
    emit succeeded(title.trimmed().isEmpty() ? fallbackTitle : title, text, sourceUrl,
                   chapters, startWordIndex);
}
