#pragma once

#include <QObject>
#include <QString>
#include <QUrl>
#include <QVariantList>

class ArticleFetcher;

/**
 * The single entry point the UI (and CLI arg, and "Open With", and drag-drop)
 * hands raw input to. Works out what it was given and routes it:
 *
 *   - http(s) URL          -> ArticleFetcher (async network fetch + extraction)
 *   - local .epub / .docx  -> DocumentExtractor
 *   - local .html / .htm   -> ArticleExtractor
 *   - any other local file -> read as UTF-8 text
 *   - anything else         -> treated as a raw block of text to read
 *
 * Emits the same succeeded()/failed() pair as ArticleFetcher so QML can bind to
 * both with one handler. Fixes the previous behaviour where a file path passed
 * on the command line was tokenised literally instead of being opened.
 */
class DocumentLoader : public QObject
{
    Q_OBJECT
public:
    explicit DocumentLoader(ArticleFetcher *fetcher, QObject *parent = nullptr);

    Q_INVOKABLE void open(const QString &input);

signals:
    /** `chapters` is `[{title,startWord}]` (EPUB only; empty otherwise) and
     *  `startWordIndex` the global word index a fresh open should begin at
     *  (past EPUB front matter; 0 otherwise). */
    void succeeded(const QString &title, const QString &text, const QUrl &sourceUrl,
                   const QVariantList &chapters, int startWordIndex);
    void failed(const QString &errorMessage);

private:
    void openLocalFile(const QString &path);
    void emitArticle(const QString &title, const QString &text, const QString &fallbackTitle,
                     const QUrl &sourceUrl, const QVariantList &chapters = {}, int startWordIndex = 0);

    ArticleFetcher *m_fetcher;
};
