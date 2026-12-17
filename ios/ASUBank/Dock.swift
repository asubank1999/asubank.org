import SwiftUI
import UIKit

struct DockItem: Identifiable {
    let id: String
    let title: String
    let icon: String
    var on = false
    var badge = 0
    let action: () -> Void
}

/// A floating rounded bar of icons with small names: the app's tab bar, and the shortcuts in Chat and Upload
struct Dock: View {
    let items: [DockItem]
    var height: CGFloat = 46

    /// iPad keeps the system tab bar, which iPadOS 18 moves to the top of the screen
    static let replacesTabBar = UIDevice.current.userInterfaceIdiom == .phone

    var body: some View {
        HStack(spacing: 2) {
            ForEach(items) { i in
                Button(action: i.action) { label(i) }
                    .buttonStyle(DockPress())
                    .accessibilityLabel(Text(LocalizedStringKey(i.title)))
                    .accessibilityValue(Text(verbatim: i.badge > 0 ? "\(i.badge)" : ""))
                    .accessibilityAddTraits(i.on ? .isSelected : [])
            }
        }
        .padding(4)
        .background(.regularMaterial, in: RoundedRectangle(cornerRadius: 24, style: .continuous))
        .overlay(RoundedRectangle(cornerRadius: 24, style: .continuous).strokeBorder(Color.primary.opacity(0.1), lineWidth: 0.7))
        .shadow(color: .black.opacity(0.18), radius: 14, y: 6)
        .frame(maxWidth: 460)
    }

    private func label(_ i: DockItem) -> some View {
        VStack(spacing: 2) {
            Image(systemName: i.icon).font(.system(size: 19, weight: .medium)).frame(height: 23)
                .scaleEffect(i.on ? 1.1 : 1)
                .animation(.spring(response: 0.3, dampingFraction: 0.5), value: i.on)
            Text(LocalizedStringKey(i.title)).font(.system(size: 10, weight: i.on ? .semibold : .medium)).lineLimit(1).minimumScaleFactor(0.75)
        }
        .foregroundColor(i.on ? .abAccent : .secondary)
        .padding(.horizontal, 2)
        .frame(maxWidth: .infinity).frame(height: height)
        .background(i.on ? Color.abAccentSoft : Color.clear, in: RoundedRectangle(cornerRadius: 19, style: .continuous))
        .overlay(alignment: .top) {
            if i.badge > 0 {
                Text(verbatim: i.badge > 99 ? "99+" : "\(i.badge)").font(.system(size: 10, weight: .bold)).foregroundColor(.white)
                    .padding(.horizontal, 5).frame(minWidth: 16, minHeight: 16).background(Color.red, in: Capsule())
                    .offset(x: 13, y: 1)
            }
        }
        .contentShape(Rectangle())
    }
}

private struct DockPress: ButtonStyle {
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? 0.92 : 1)
            .animation(.spring(response: 0.25, dampingFraction: 0.6), value: configuration.isPressed)
    }
}
