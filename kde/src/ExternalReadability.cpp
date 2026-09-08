#include "ExternalReadability.h"

#include <QCoreApplication>
#include <QDir>
#include <QFileInfo>
#include <QJsonDocument>
#include <QJsonObject>
#include <QProcess>
#include <QStandardPaths>

namespace {

constexpr int kTimeoutMs = 10000;

QString resolveBinary()
{
    const QString exeDir = QCoreApplication::applicationDirPath();
    const QStringList candidates = {
        exeDir + QStringLiteral("/../libexec/rsvp-reader/go-readability"), // installed
        exeDir + QStringLiteral("/go-readability"),                        // dev / build tree
    };
    for (const QString &candidate : candidates) {
        const QFileInfo info(candidate);
        if (info.exists() && info.isFile() && info.isExecutable()) {
            return info.absoluteFilePath();
        }
    }
    return QStandardPaths::findExecutable(QStringLiteral("go-readability"));
}

/** Runs `go-readability <args> -` with `html` on stdin. Returns stdout, or
 *  nullopt on any failure. */
std::optional<QString> runOnce(const QString &binary, const QStringList &args, const QByteArray &html)
{
    QProcess process;
    process.start(binary, QStringList(args) << QStringLiteral("-"));
    if (!process.waitForStarted(kTimeoutMs)) {
        return std::nullopt;
    }
    process.write(html);
    process.closeWriteChannel();
    if (!process.waitForFinished(kTimeoutMs)) {
        process.kill();
        process.waitForFinished(1000);
        return std::nullopt;
    }
    if (process.exitStatus() != QProcess::NormalExit || process.exitCode() != 0) {
        return std::nullopt;
    }
    return QString::fromUtf8(process.readAllStandardOutput());
}

} // namespace

namespace ExternalReadability {

QString binaryPath()
{
    static const QString path = resolveBinary();
    return path;
}

std::optional<ExtractedArticle> run(const QString &html)
{
    const QString binary = binaryPath();
    if (binary.isEmpty()) {
        return std::nullopt;
    }

    const QByteArray htmlBytes = html.toUtf8();

    // --force: also parse pages that don't pass go-readability's "is this
    // readerable" pre-check (short blog posts, unusual markup). Without it the
    // CLI bails on borderline-but-real articles and we drop to the weaker
    // heuristic; the "might not have article contents" note goes to stderr.
    const auto body = runOnce(binary, {QStringLiteral("--force"), QStringLiteral("--text")}, htmlBytes);
    if (!body || body->trimmed().isEmpty()) {
        return std::nullopt;
    }

    ExtractedArticle article;
    article.text = body->trimmed();

    if (const auto metadata =
            runOnce(binary, {QStringLiteral("--force"), QStringLiteral("--metadata")}, htmlBytes)) {
        const QJsonDocument doc = QJsonDocument::fromJson(metadata->toUtf8());
        if (doc.isObject()) {
            article.title = doc.object().value(QStringLiteral("title")).toString();
        }
    }

    return article;
}

} // namespace ExternalReadability
