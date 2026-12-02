//
//  FavouriteFoodsModel.swift
//  Kalorie
//
//  Created by Josef Antoni on 02.12.2026.
//

import Foundation

struct FavouriteFoodsDomain: Equatable {

    // MARK: - Properties

    let favourites: [FoodItemDomain]
    let recommended: [FoodItemDomain]
}
