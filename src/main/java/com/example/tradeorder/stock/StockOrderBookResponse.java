package com.example.tradeorder.stock;

import com.example.tradeorder.matching.OrderBookDepth;

public record StockOrderBookResponse(String symbol, OrderBookDepth depth) {}
