import BitcoinsApp
import SwiftUI
import UIKit

// Hospeda o UIViewController do Compose Multiplatform (frontend/ios-app, MainViewController.kt).
struct ContentView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
