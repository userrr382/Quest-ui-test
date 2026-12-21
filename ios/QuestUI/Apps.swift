import SwiftUI
import WebKit
import ARKit
import AVFoundation

// MARK: камера

struct CameraApp: View {
    @EnvironmentObject var model: AppModel
    @ObservedObject var ar: ARManager

    var body: some View {
        let denied = AVCaptureDevice.authorizationStatus(for: .video) == .denied
        ZStack {
            Color.black
            if denied {
                VStack(spacing: 10) {
                    Image(systemName: "camera.fill").font(.system(size: 30)).foregroundColor(.white)
                    Text("Нужен доступ к камере. Разрешите его в настройках iOS.")
                        .font(.system(size: 13))
                        .foregroundColor(.white)
                        .multilineTextAlignment(.center)
                        .padding(.horizontal, 20)
                }
            } else if model.passthrough {
                Text("Passthrough включён: изображение с камеры показано на фоне")
                    .font(.system(size: 13))
                    .foregroundColor(.white)
                    .multilineTextAlignment(.center)
                    .padding(16)
                    .frame(maxHeight: .infinity, alignment: .top)
            } else if let img = ar.preview {
                Image(uiImage: img)
                    .resizable()
                    .scaledToFill()
            } else {
                ProgressView().tint(.white)
            }
            VStack {
                Spacer()
                HStack(spacing: 18) {
                    Spacer()
                    TapButton("shot", action: { model.takePhoto() }) {
                        Circle()
                            .strokeBorder(Color.white, lineWidth: 3)
                            .background(Circle().fill(Color.white).padding(6))
                            .frame(width: 58, height: 58)
                    }
                    TapButton("pt", action: { model.passthrough.toggle() }) {
                        Image(systemName: model.passthrough ? "eye.fill" : "eye.slash.fill")
                            .foregroundColor(.white)
                            .frame(width: 42, height: 42)
                            .background(Color.black.opacity(0.4))
                            .clipShape(Circle())
                    }
                    Spacer()
                }
                .padding(.bottom, 14)
            }
        }
        .clipShape(RoundedRectangle(cornerRadius: 28, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 28, style: .continuous).stroke(Q.panelStroke, lineWidth: 1))
    }
}

// MARK: браузер

final class WebBox: ObservableObject {
    let web = WKWebView(frame: .zero)
    @Published var address = "https://duckduckgo.com"
    private var obs: NSKeyValueObservation?

    init() {
        web.isOpaque = false
        web.backgroundColor = .clear
        if let u = URL(string: address) { web.load(URLRequest(url: u)) }
        obs = web.observe(\.url, options: [.new]) { [weak self] w, _ in
            if let s = w.url?.absoluteString { self?.address = s }
        }
    }

    func go() {
        let t = address.trimmingCharacters(in: .whitespacesAndNewlines)
        var s = t
        if t.isEmpty {
            s = "https://duckduckgo.com"
        } else if t.hasPrefix("http://") || t.hasPrefix("https://") {
            s = t
        } else if !t.contains(" ") && t.contains(".") {
            s = "https://" + t
        } else {
            let q = t.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? t
            s = "https://duckduckgo.com/?q=" + q
        }
        if let u = URL(string: s) { web.load(URLRequest(url: u)) }
    }
}

struct WebRep: UIViewRepresentable {
    let web: WKWebView
    func makeUIView(context: Context) -> WKWebView { web }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}

struct BrowserApp: View {
    @StateObject private var box = WebBox()

    var body: some View {
        VStack(spacing: 0) {
            HStack(spacing: 8) {
                smallBtn("chevron.left") { if box.web.canGoBack { box.web.goBack() } }
                smallBtn("arrow.clockwise") { box.web.reload() }
                TextField("Адрес или поиск", text: $box.address)
                    .textInputAutocapitalization(.never)
                    .autocorrectionDisabled(true)
                    .keyboardType(.URL)
                    .submitLabel(.go)
                    .onSubmit { box.go() }
                    .font(.system(size: 13))
                    .foregroundColor(Q.textPrimary)
                    .padding(.horizontal, 14)
                    .padding(.vertical, 9)
                    .background(Q.pill)
                    .clipShape(Capsule())
                smallBtn("arrow.right") { box.go() }
            }
            .padding(12)
            WebRep(web: box.web)
                .clipShape(RoundedRectangle(cornerRadius: 22, style: .continuous))
                .padding(.horizontal, 8)
                .padding(.bottom, 8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(28)
    }

    private func smallBtn(_ symbol: String, _ action: @escaping () -> Void) -> some View {
        TapButton("b-\(symbol)", action: action) {
            Image(systemName: symbol)
                .font(.system(size: 14, weight: .semibold))
                .foregroundColor(Q.textPrimary)
                .frame(width: 34, height: 34)
                .background(Q.pill)
                .clipShape(Circle())
        }
    }
}

// MARK: заметки

struct NotesApp: View {
    @AppStorage("quest_notes") private var text = ""

    var body: some View {
        ZStack(alignment: .topLeading) {
            TextEditor(text: $text)
                .scrollContentBackground(.hidden)
                .font(.system(size: 15))
                .foregroundColor(Q.textPrimary)
            if text.isEmpty {
                Text("Начните писать…")
                    .font(.system(size: 15))
                    .foregroundColor(Q.textSecondary)
                    .padding(.top, 8)
                    .padding(.leading, 5)
                    .allowsHitTesting(false)
            }
        }
        .padding(18)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(28)
    }
}

// MARK: калькулятор

struct CalcApp: View {
    @State private var disp = "0"
    @State private var acc: Double?
    @State private var op: Character?
    @State private var fresh = true

    private let rows: [[String]] = [
        ["C", "±", "%", "÷"],
        ["7", "8", "9", "×"],
        ["4", "5", "6", "-"],
        ["1", "2", "3", "+"],
        ["0", ".", "="]
    ]

    var body: some View {
        VStack(spacing: 0) {
            Text(disp)
                .font(.system(size: 34))
                .foregroundColor(Q.textPrimary)
                .lineLimit(1)
                .minimumScaleFactor(0.5)
                .frame(maxWidth: .infinity, alignment: .trailing)
                .padding(.horizontal, 8)
                .padding(.vertical, 10)
            ForEach(0..<rows.count, id: \.self) { r in
                HStack(spacing: 0) {
                    ForEach(rows[r], id: \.self) { k in
                        key(k)
                    }
                }
                .frame(maxHeight: .infinity)
            }
        }
        .padding(12)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(28)
    }

    private func key(_ k: String) -> some View {
        let isOp = ["÷", "×", "-", "+", "="].contains(k)
        return TapButton("calc-\(k)", action: { press(k) }) {
            Text(k)
                .font(.system(size: 18, weight: .medium))
                .foregroundColor(isOp ? Q.onSelected : Q.textPrimary)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .background(isOp ? Q.pillSelected : Q.pill)
                .clipShape(Capsule())
                .padding(3)
        }
        .frame(maxWidth: .infinity)
        .layoutPriority(k == "0" ? 2 : 1)
    }

    private func fmt(_ d: Double) -> String {
        if d.isNaN || d.isInfinite { return "Ошибка" }
        if d == d.rounded() && abs(d) < 1e12 { return String(Int64(d)) }
        return String(String(d).prefix(14))
    }

    private func calc(_ a: Double, _ b: Double, _ o: Character) -> Double {
        switch o {
        case "+": return a + b
        case "-": return a - b
        case "×": return a * b
        case "÷": return b == 0 ? Double.nan : a / b
        default: return b
        }
    }

    private func press(_ k: String) {
        let cur = Double(disp) ?? 0
        switch k {
        case "C":
            disp = "0"; acc = nil; op = nil; fresh = true
        case "±":
            if disp != "0" && disp != "Ошибка" {
                disp = disp.hasPrefix("-") ? String(disp.dropFirst()) : "-" + disp
            }
        case "%":
            disp = fmt(cur / 100); fresh = true
        case "+", "-", "×", "÷":
            if let a = acc, let o = op, !fresh {
                let r = calc(a, cur, o)
                disp = fmt(r)
                acc = r.isNaN ? nil : r
            } else {
                acc = cur
            }
            op = k.first
            fresh = true
        case "=":
            if let a = acc, let o = op {
                disp = fmt(calc(a, cur, o))
                acc = nil; op = nil; fresh = true
            }
        default:
            if fresh {
                disp = k == "." ? "0." : k
                fresh = false
            } else if k == "." && disp.contains(".") {
                // вторая точка не нужна
            } else if disp.count < 14 {
                disp = (disp == "0" && k != ".") ? k : disp + k
            }
        }
    }
}

// MARK: сообщения и друзья

struct ChatApp: View {
    private let chats: [(String, String, UInt32, Int)] = [
        ("Алекс", "Го играть?", 0xFF7A4BF7, 2),
        ("Мира", "Скинь ссылку", 0xFF1FB89F, 0),
        ("Дэн", "Буду через 5 минут", 0xFFFF8A4A, 1),
        ("Лея", "Смотрим кино?", 0xFF4A5AB8, 0)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Сообщения")
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(Q.textPrimary)
            ForEach(0..<chats.count, id: \.self) { i in
                HStack(spacing: 10) {
                    Circle().fill(Color(argb: chats[i].2)).frame(width: 38, height: 38)
                        .overlay(Text(String(chats[i].0.prefix(1))).foregroundColor(.white).font(.system(size: 15, weight: .semibold)))
                    VStack(alignment: .leading, spacing: 1) {
                        Text(chats[i].0).font(.system(size: 14, weight: .medium)).foregroundColor(Q.textPrimary)
                        Text(chats[i].1).font(.system(size: 12)).foregroundColor(Q.textSecondary).lineLimit(1)
                    }
                    Spacer()
                    if chats[i].3 > 0 {
                        Text("\(chats[i].3)")
                            .font(.system(size: 11, weight: .bold))
                            .foregroundColor(.white)
                            .frame(width: 20, height: 20)
                            .background(Q.accent)
                            .clipShape(Circle())
                    }
                }
            }
            Spacer()
        }
        .padding(18)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(28)
    }
}

struct FriendsApp: View {
    private let friends: [(String, String, UInt32, Bool)] = [
        ("Алекс", "В игре · Beat Arena", 0xFF7A4BF7, true),
        ("Мира", "В сети", 0xFF1FB89F, true),
        ("Дэн", "В игре · Sky Racer", 0xFFFF8A4A, true),
        ("Лея", "Была 20 мин назад", 0xFF4A5AB8, false),
        ("Тим", "Не в сети", 0xFFB8664A, false)
    ]

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            Text("Друзья")
                .font(.system(size: 16, weight: .semibold))
                .foregroundColor(Q.textPrimary)
            ForEach(0..<friends.count, id: \.self) { i in
                HStack(spacing: 10) {
                    Circle().fill(Color(argb: friends[i].2)).frame(width: 38, height: 38)
                        .overlay(Text(String(friends[i].0.prefix(1))).foregroundColor(.white).font(.system(size: 15, weight: .semibold)))
                    VStack(alignment: .leading, spacing: 1) {
                        Text(friends[i].0).font(.system(size: 14, weight: .medium)).foregroundColor(Q.textPrimary)
                        Text(friends[i].1).font(.system(size: 12)).foregroundColor(Q.textSecondary).lineLimit(1)
                    }
                    Spacer()
                    Circle().fill(friends[i].3 ? Color.green : Color.gray).frame(width: 8, height: 8)
                }
            }
            Spacer()
        }
        .padding(18)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .panelBackground(28)
    }
}
