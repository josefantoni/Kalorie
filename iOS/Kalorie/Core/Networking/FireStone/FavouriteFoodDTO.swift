//
//  FavouriteFoodDTO.swift
//  Kalorie
//
//  Created by Josef Antoni on 12.08.2026.
//

import Foundation
import MacroKit

struct FavouriteFoodDTO: Codable {

    // MARK: - Properties

    let id: String
    let foodItemKind: FoodItemKind
    let czName: String
    let skName: String
    let engName: String
    let weight: Double
    let date: TimeInterval
    let energyKJ: Double?
    let caloriesPerHundredGrams: Double
    let fat: Double
    let fatSaturated: Double?
    let fatUnsaturatedFattyAcids: Double
    let carbohydrate: Double
    let carbohydratePureSugar: Double
    let fiber: Double?
    let protein: Double
    let salt: Double
    let favouritedAt: TimeInterval?
    let recommendedOrder: Int?
    let portions: [FoodPortionDTO]?
    let measureUnit: String?
    let alcoholByVolume: Double?
    let photoUrl: String?

    // MARK: - Coding keys

    enum CodingKeys: String, CodingKey {
        case id, weight, date, fat, carbohydrate, protein, salt, fiber, portions
        case czName = "cz_name"
        case skName = "sk_name"
        case engName = "eng_name"
        case energyKJ = "energy_kj"
        case caloriesPerHundredGrams = "calories_per_hundred_grams"
        case fatSaturated = "fat_saturated"
        case fatUnsaturatedFattyAcids = "fat_unsaturated_fatty_acids"
        case carbohydratePureSugar = "carbohydrate_pure_sugar"
        case favouritedAt = "favourited_at"
        case recommendedOrder = "recommended_order"
        case foodItemKind = "food_item_kind"
        case measureUnit = "measure_unit"
        case alcoholByVolume = "alcohol_by_volume"
        case photoUrl = "photo_url"
    }

    // MARK: - Init

    init(item: FoodItemDomain, favouritedAt: Date?, recommendedOrder: Int? = nil) {
        id = item.id
        foodItemKind = item.kind
        czName = item.czName
        skName = item.skName
        engName = item.engName
        weight = item.weight
        date = item.date.timeIntervalSince1970
        energyKJ = item.energyKJ
        caloriesPerHundredGrams = item.caloriesPerHundredGrams
        fat = item.fat
        fatSaturated = item.fatSaturated
        fatUnsaturatedFattyAcids = item.fatUnsaturatedFattyAcids
        carbohydrate = item.carbohydrate
        carbohydratePureSugar = item.carbohydratePureSugar
        fiber = item.fiber
        protein = item.protein
        salt = item.salt
        self.favouritedAt = favouritedAt?.timeIntervalSince1970
        self.recommendedOrder = recommendedOrder
        portions = item.portions.map(FoodPortionDTO.init(portion:))
        measureUnit = item.measure.rawValue
        alcoholByVolume = item.alcoholByVolume
        photoUrl = item.photoURL?.absoluteString
    }

    // MARK: - Functions

    func asDomain() -> FoodItemDomain {
        FoodItemDomain(
            id: id,
            kind: foodItemKind,
            czName: czName,
            skName: skName,
            engName: engName,
            weight: weight,
            date: Date(timeIntervalSince1970: date),
            energyKJ: energyKJ ?? MacrosKt.energyKJFromMacros(fat: fat, carbohydrate: carbohydrate, protein: protein),
            caloriesPerHundredGrams: caloriesPerHundredGrams,
            fat: fat,
            fatSaturated: fatSaturated,
            fatUnsaturatedFattyAcids: fatUnsaturatedFattyAcids,
            carbohydrate: carbohydrate,
            carbohydratePureSugar: carbohydratePureSugar,
            fiber: fiber,
            protein: protein,
            salt: salt,
            portions: portions?.map { $0.asDomain() } ?? [],
            measure: measureUnit.flatMap(FoodMeasure.init(rawValue:)) ?? .grams,
            alcoholByVolume: alcoholByVolume,
            photoURL: photoUrl.flatMap(URL.init(string:))
        )
    }
}

struct FavouritesDocumentDTO: Decodable {

    // MARK: - Properties

    let entries: [String: FavouriteFoodDTO]

    // MARK: - Coding keys

    enum CodingKeys: String, CodingKey {
        case entries
    }

    // MARK: - Init

    init(from decoder: Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        let lossyEntries = try container.decodeIfPresent([String: LossyEntry].self, forKey: .entries) ?? [:]
        entries = lossyEntries.compactMapValues(\.entry)
    }

    // MARK: - Types

    private struct LossyEntry: Decodable {
        let entry: FavouriteFoodDTO?

        init(from decoder: Decoder) throws {
            entry = try? FavouriteFoodDTO(from: decoder)
        }
    }
}
