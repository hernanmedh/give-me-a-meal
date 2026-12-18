import SwiftUI
import UIKit
import ComposeApp

@main
struct GiveMeAMealApp: App {
    var body: some Scene {
        WindowGroup { PantryView().ignoresSafeArea() }
    }
}

struct PantryView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }
    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}
