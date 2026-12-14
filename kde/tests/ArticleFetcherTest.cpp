#include <QFile>
#include <QSignalSpy>
#include <QTemporaryDir>
#include <QTest>
#include <QUrl>

#include "ArticleFetcher.h"

// fetch() reads the URL via QNetworkAccessManager (which also handles
// file:// URLs, so these run fully offline) and, since the fix for the
// GUI-thread-blocking bug, hands the response to a QtConcurrent worker for
// extraction -- these tests exist to prove that thread hop actually delivers
// succeeded()/failed() back on the calling thread, not just that the code
// compiles.
class ArticleFetcherTest : public QObject
{
    Q_OBJECT

private slots:
    void fetchLocalFileExtractsArticleViaHeuristic()
    {
        QTemporaryDir dir;
        QVERIFY(dir.isValid());
        const QString path = dir.filePath(QStringLiteral("article.html"));
        QFile file(path);
        QVERIFY(file.open(QIODevice::WriteOnly));
        file.write(QByteArrayLiteral(
            "<html><head><title>Ignored</title></head><body>"
            "<nav>skip this nav text</nav>"
            "<article><p>First paragraph of the real article body, long enough to "
            "plausibly win the heuristic's per-container word count.</p>"
            "<p>Second paragraph continuing the same article body.</p></article>"
            "</body></html>"));
        file.close();

        ArticleFetcher fetcher;
        // Force the in-tree heuristic path so this test doesn't depend on the
        // go-readability binary existing in the test environment.
        fetcher.setUseExternalReadability(false);

        QSignalSpy succeededSpy(&fetcher, &ArticleFetcher::succeeded);
        QSignalSpy failedSpy(&fetcher, &ArticleFetcher::failed);
        fetcher.fetch(QUrl::fromLocalFile(path));

        QVERIFY(succeededSpy.wait(5000));
        QCOMPARE(failedSpy.count(), 0);
        QCOMPARE(succeededSpy.count(), 1);
        const QString text = succeededSpy.at(0).at(1).toString();
        QVERIFY(text.contains(QStringLiteral("First paragraph")));
        QVERIFY(!text.contains(QStringLiteral("skip this nav text")));
    }

    void oversizedResponseIsRefused()
    {
        QTemporaryDir dir;
        QVERIFY(dir.isValid());
        const QString path = dir.filePath(QStringLiteral("big.html"));
        QFile file(path);
        QVERIFY(file.open(QIODevice::WriteOnly));
        file.write(QByteArray(4096, 'a'));
        file.close();

        ArticleFetcher fetcher;
        fetcher.setUseExternalReadability(false);
        fetcher.setMaxResponseBytes(1024);

        QSignalSpy succeededSpy(&fetcher, &ArticleFetcher::succeeded);
        QSignalSpy failedSpy(&fetcher, &ArticleFetcher::failed);
        fetcher.fetch(QUrl::fromLocalFile(path));

        QVERIFY(failedSpy.wait(5000));
        QCOMPARE(succeededSpy.count(), 0);
        QVERIFY(failedSpy.at(0).at(0).toString().contains(QStringLiteral("too large")));
    }

    void fetchMissingLocalFileEmitsFailed()
    {
        ArticleFetcher fetcher;
        fetcher.setUseExternalReadability(false);

        QSignalSpy succeededSpy(&fetcher, &ArticleFetcher::succeeded);
        QSignalSpy failedSpy(&fetcher, &ArticleFetcher::failed);
        fetcher.fetch(QUrl::fromLocalFile(QStringLiteral("/nonexistent/path/does-not-exist.html")));

        QVERIFY(failedSpy.wait(5000));
        QCOMPARE(succeededSpy.count(), 0);
        QCOMPARE(failedSpy.count(), 1);
    }
};

QTEST_GUILESS_MAIN(ArticleFetcherTest)
#include "ArticleFetcherTest.moc"
