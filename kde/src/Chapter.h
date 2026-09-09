#pragma once

#include <QJsonArray>
#include <QJsonObject>
#include <QString>
#include <QVector>

/**
 * One entry in a document's table of contents. `startWord` is a global word
 * index in the same numbering RsvpChunk::wordStart uses -- i.e. the count of
 * whitespace-separated words in the flattened document text that precede this
 * chapter -- so the engine can map a chapter to a chunk with a plain
 * lower_bound.
 */
struct Chapter {
    QString title;
    int startWord = 0;
};

/** Serialises chapters to a compact JSON array `[{"title","startWord"}, ...]`
 *  for storage in the library's `chaptersJson` column. */
inline QJsonArray chaptersToJson(const QVector<Chapter> &chapters)
{
    QJsonArray array;
    for (const Chapter &chapter : chapters) {
        array.append(QJsonObject{
            {QStringLiteral("title"), chapter.title},
            {QStringLiteral("startWord"), chapter.startWord},
        });
    }
    return array;
}

/** Reads back chaptersToJson(). Tolerant of missing/mistyped fields and of
 *  non-object array members (skipped), so a hand-edited or older-format column
 *  degrades to "no chapters" rather than throwing. */
inline QVector<Chapter> chaptersFromJson(const QJsonArray &array)
{
    QVector<Chapter> chapters;
    chapters.reserve(array.size());
    for (const QJsonValue &value : array) {
        if (!value.isObject()) {
            continue;
        }
        const QJsonObject object = value.toObject();
        Chapter chapter;
        chapter.title = object.value(QStringLiteral("title")).toString();
        chapter.startWord = object.value(QStringLiteral("startWord")).toInt(0);
        if (chapter.startWord < 0) {
            chapter.startWord = 0;
        }
        chapters.append(chapter);
    }
    return chapters;
}
