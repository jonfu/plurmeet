import SwiftUI
import CoreImage.CIFilterBuiltins

#if canImport(UIKit)
import UIKit
#endif

struct QRCodeDisplayView: View {
    let payload: String
    var body: some View {
        VStack(spacing: 12) {
            if let image = QRCodeGenerator.image(for: payload) {
                Image(uiImage: image)
                    .interpolation(.none)
                    .resizable()
                    .scaledToFit()
                    .frame(maxWidth: 220, maxHeight: 220)
                    .padding(12)
                    .background(Color.white)
                    .clipShape(RoundedRectangle(cornerRadius: 12, style: .continuous))
            } else {
                Text("QR unavailable")
                    .foregroundStyle(.secondary)
            }
            Text(payload)
                .font(.system(.title3, design: .monospaced).weight(.semibold))
                .textSelection(.enabled)
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel("Crew session QR for \(payload)")
    }
}

/// Camera QR scan stub — wires permission string; real AVFoundation scanner is a follow-up.
struct QRScanStubView: View {
    var onSimulateScan: (String) -> Void

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: "qrcode.viewfinder")
                .font(.system(size: 56))
                .foregroundStyle(.secondary)
            Text("QR Scan (stub)")
                .font(.headline)
            Text("Camera permission is declared for a future AVFoundation scanner. For now, simulate a join code.")
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .multilineTextAlignment(.center)
                .padding(.horizontal)
            Button("Simulate scan of demo code") {
                onSimulateScan("RAVE01")
            }
            .buttonStyle(.borderedProminent)
        }
        .padding()
    }
}

enum QRCodeGenerator {
    static func image(for string: String, scale: CGFloat = 10) -> UIImage? {
        let filter = CIFilter.qrCodeGenerator()
        filter.message = Data(string.utf8)
        filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let transformed = output.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        let context = CIContext()
        guard let cg = context.createCGImage(transformed, from: transformed.extent) else { return nil }
        return UIImage(cgImage: cg)
    }
}
