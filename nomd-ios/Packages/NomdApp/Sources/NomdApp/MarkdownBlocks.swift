import SwiftUI

/// What a language model wrote, its Markdown in blocks: headings, list items, tables and paragraphs, each with its inline Markdown (bold, italics, links).
struct MarkdownBlocks: View {
    let text: String

    var body: some View {
        VStack(alignment: .leading, spacing: 8) {
            ForEach(Array(blocks.enumerated()), id: \.offset) { _, block in
                switch block {
                case .heading(let level, let line):
                    Text(.init(line)).font(level <= 2 ? .title3.bold() : .headline).padding(.top, 4)
                case .item(let mark, let line, let depth):
                    HStack(alignment: .firstTextBaseline, spacing: 6) {
                        Text(mark).monospacedDigit()
                        Text(.init(line))
                    }
                    .padding(.leading, CGFloat(depth) * 16)
                case .paragraph(let line):
                    Text(.init(line))
                case .table(let rows):
                    table(rows)
                }
            }
        }
        .textSelection(.enabled)
    }

    /// A table as wide as its columns, moved sideways when that is wider than the screen; its first row is the heading.
    private func table(_ rows: [[String]]) -> some View {
        let columns = rows.map(\.count).max() ?? 0
        return ScrollView(.horizontal, showsIndicators: false) {
            Grid(alignment: .topLeading, horizontalSpacing: 14, verticalSpacing: 4) {
                ForEach(Array(rows.enumerated()), id: \.offset) { index, row in
                    GridRow {
                        ForEach(0..<columns, id: \.self) { column in
                            Text(.init(column < row.count ? row[column] : ""))
                                .font(index == 0 ? .footnote.bold() : .footnote).lineLimit(1)
                        }
                    }
                }
            }
            .padding(8)
        }
        .background(Color.secondary.opacity(0.08), in: RoundedRectangle(cornerRadius: 8))
    }

    enum Block {
        case heading(Int, String)
        case item(String, String, Int)
        case paragraph(String)
        case table([[String]])
    }

    var blocks: [Block] {
        var result: [Block] = []
        var paragraph: [String] = []
        var table: [[String]] = []
        func flush() {
            if !paragraph.isEmpty {
                result.append(.paragraph(paragraph.joined(separator: " ")))
                paragraph = []
            }
            if !table.isEmpty {
                result.append(.table(table))
                table = []
            }
        }
        for raw in text.components(separatedBy: .newlines) {
            let indent = raw.prefix { $0 == " " }.count
            let line = raw.trimmingCharacters(in: .whitespaces)
            if line.hasPrefix("|") {
                if !paragraph.isEmpty { flush() }
                // the line under the heading only draws the table
                if !line.allSatisfy({ "|:- ".contains($0) }) {
                    table.append(line.trimmingCharacters(in: CharacterSet(charactersIn: "|"))
                        .components(separatedBy: "|").map { $0.trimmingCharacters(in: .whitespaces) })
                }
                continue
            }
            if !table.isEmpty { flush() }
            if line.isEmpty || line == "---" || line == "***" {
                flush()
                continue
            }
            if line.hasPrefix("#") {
                flush()
                let level = line.prefix { $0 == "#" }.count
                result.append(.heading(level, String(line.dropFirst(level)).trimmingCharacters(in: .whitespaces)))
            } else if line.hasPrefix("- ") || line.hasPrefix("* ") || line.hasPrefix("+ ") {
                flush()
                result.append(.item("•", String(line.dropFirst(2)), indent / 2))
            } else if let dot = line.firstIndex(of: "."), line[..<dot].allSatisfy(\.isNumber), !line[..<dot].isEmpty,
                      line[line.index(after: dot)...].hasPrefix(" ") {
                flush()
                result.append(.item(String(line[...dot]), String(line[line.index(dot, offsetBy: 2)...]), indent / 2))
            } else {
                paragraph.append(line)
            }
        }
        flush()
        return result
    }
}
