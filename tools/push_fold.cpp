// Works out the all-in or fold ranges in app/src/main/resources/push_fold.txt.
//
//   g++ -O3 -march=native -pthread tools/push_fold.cpp -o /tmp/push_fold && /tmp/push_fold > app/src/main/resources/push_fold.txt
//
// Model: 9 players with equal stacks, blinds 0.5/1 and a 1 big blind ante paid by the big blind. Everyone folds to the
// player who goes all-in, and at most one player calls. Chips only: no prize money. "check" as an argument solves
// the two-player game without antes instead, whose answer at 10 big blinds is well known (push 58.3%, call 37.4%).
#include <algorithm>
#include <array>
#include <cstdint>
#include <cstdio>
#include <random>
#include <string>
#include <thread>
#include <vector>

constexpr int N = 169, SEATS = 8;  // Seats that can push: UTG first, SB last. The big blind is seat 8.
const char* NAMES[SEATS] = {"UTG", "UTG1", "UTG2", "LJ", "HJ", "CO", "BTN", "SB"};
using Range = std::array<double, N>;

double equity[N][N];  // Row's share of the pot against column.
double pairs[N][N];   // Ways to deal both hands at once.
std::vector<std::array<int, 2>> combos[N];

int straight(int ranks) {  // Highest card of the best straight + 1, or 0. Bit 12 is the ace.
    int m = (ranks << 1) | (ranks >> 12 & 1);
    m = m & m >> 1 & m >> 2 & m >> 3 & m >> 4;
    return m ? 32 - __builtin_clz(m) : 0;
}

int top(int ranks, int n) {  // Keeps the n highest ranks.
    while (__builtin_popcount(ranks) > n) ranks &= ranks - 1;
    return ranks;
}

int strength(const int* cards) {
    int suits[4] = {}, seen[4] = {};  // seen[k]: ranks held at least k + 1 times.
    for (int i = 0; i < 7; i++) {
        int bit = 1 << (cards[i] >> 2);
        suits[cards[i] & 3] |= bit;
        for (int k = 3; k > 0; k--) if (seen[k - 1] & bit) seen[k] |= bit;
        seen[0] |= bit;
    }
    int all = seen[0], flush = 0;
    for (int s : suits) if (__builtin_popcount(s) >= 5) flush = s;
    if (flush) if (int s = straight(flush)) return 8 << 26 | s;
    if (seen[3]) return 7 << 26 | seen[3] << 13 | top(all & ~seen[3], 1);
    int trips = top(seen[2], 1), pair = top(seen[1] & ~trips, 1);
    if (trips && pair) return 6 << 26 | trips << 13 | pair;
    if (flush) return 5 << 26 | top(flush, 5);
    if (int s = straight(all)) return 4 << 26 | s;
    if (trips) return 3 << 26 | trips << 13 | top(all & ~trips, 2);
    int two = top(seen[1], 2);
    if (__builtin_popcount(two) == 2) return 2 << 26 | two << 13 | top(all & ~two, 1);
    if (pair) return 1 << 26 | pair << 13 | top(all & ~pair, 3);
    return top(all, 5);
}

void dealHands() {
    for (int row = 0; row < 13; row++) for (int col = 0; col < 13; col++) {  // Same layout as the chart: aces first.
        int a = 12 - std::min(row, col), b = 12 - std::max(row, col);
        for (int s = 0; s < 4; s++) for (int t = 0; t < 4; t++) {
            if (row == col ? s < t : col > row ? s == t : s != t) combos[row * 13 + col].push_back({a * 4 + s, b * 4 + t});
        }
    }
}

void compare(int first, int step, int samples) {
    std::mt19937 rng(first + 1);
    for (int i = first; i < N; i += step) for (int j = i; j < N; j++) {
        std::vector<std::array<int, 4>> deals;
        for (auto& x : combos[i]) for (auto& y : combos[j])
            if (x[0] != y[0] && x[0] != y[1] && x[1] != y[0] && x[1] != y[1]) deals.push_back({x[0], x[1], y[0], y[1]});
        double won = 0;
        for (int n = 0; n < samples; n++) {
            auto& d = deals[n % deals.size()];
            uint64_t used = 1ull << d[0] | 1ull << d[1] | 1ull << d[2] | 1ull << d[3];
            int a[7] = {d[0], d[1]}, b[7] = {d[2], d[3]};
            for (int k = 2; k < 7;) {
                int card = rng() % 52;
                if (used >> card & 1) continue;
                used |= 1ull << card;
                a[k] = b[k] = card;
                k++;
            }
            int x = strength(a), y = strength(b);
            won += x > y ? 1 : x == y ? 0.5 : 0;
        }
        pairs[i][j] = pairs[j][i] = deals.size();
        equity[i][j] = i == j ? 0.5 : won / samples;
        equity[j][i] = 1 - equity[i][j];
    }
}

double posted(int seat) { return seat == 8 ? 1 : seat == 7 ? 0.5 : 0; }

struct Solution { Range push, call[9]; };

/** Fictitious play: each side keeps moving a little towards its best answer to the other. */
Solution solve(int seat, double stack, double ante) {
    double dead = 1.5 + ante;
    Solution s;
    s.push.fill(0.5);
    for (auto& c : s.call) c.fill(0.3);
    for (int round = 1; round <= 4000; round++) {
        double step = 2.0 / (round + 2);
        Range next;
        for (int h = 0; h < N; h++) {
            double nobody = 1, value = 0;
            for (int j = seat + 1; j <= 8; j++) {
                double called = 0, all = 0, share = 0;
                for (int v = 0; v < N; v++) {
                    double w = pairs[h][v];
                    all += w;
                    called += w * s.call[j][v];
                    share += w * s.call[j][v] * equity[h][v];
                }
                // The pot holds both stacks and whatever the players who folded had put in.
                double pot = 2 * stack + dead - posted(seat) - posted(j);
                value += nobody / all * (share * pot - called * (stack - posted(seat)));
                nobody *= 1 - called / all;
            }
            next[h] = value + nobody * dead > 0;
        }
        for (int h = 0; h < N; h++) s.push[h] += step * (next[h] - s.push[h]);
        for (int j = seat + 1; j <= 8; j++) for (int h = 0; h < N; h++) {
            double all = 0, share = 0;
            for (int v = 0; v < N; v++) {
                all += pairs[h][v] * s.push[v];
                share += pairs[h][v] * s.push[v] * equity[h][v];
            }
            double pot = 2 * stack + dead - posted(seat) - posted(j);
            s.call[j][h] += step * ((share * pot > all * (stack - posted(j))) - s.call[j][h]);
        }
    }
    return s;
}

double percent(const Range& r) {
    double n = 0;
    for (int h = 0; h < N; h++) n += r[h] * combos[h].size();
    return n / 13.26;
}

std::string bits(const Range& r) {
    std::string s;
    for (double x : r) s += x >= 0.5 ? '1' : '0';
    return s;
}

int main(int argc, char**) {
    dealHands();
    std::vector<std::thread> threads;
    for (int t = 0; t < 4; t++) threads.emplace_back(compare, t, 4, 48000);
    for (auto& t : threads) t.join();
    if (argc > 1) {
        printf("AA-KK %.3f  AKs-QQ %.3f  AKo-22 %.3f\n", equity[0][14], equity[1][28], equity[13][168]);
        auto s = solve(7, 10, 0);
        printf("Two players, 10 big blinds, no ante: push %.1f%%, call %.1f%%\n", percent(s.push), percent(s.call[8]));
        return 0;
    }
    std::vector<std::string> lines(13 * SEATS);
    threads.clear();
    for (int t = 0; t < 4; t++) threads.emplace_back([&, t] {
        for (int i = t; i < 13 * SEATS; i += 4) {
            int stack = i / SEATS + 3, seat = i % SEATS;
            auto s = solve(seat, stack, 1);
            fprintf(stderr, "%d %s push %.1f call %.1f\n", stack, NAMES[seat], percent(s.push), percent(s.call[8]));
            lines[i] = std::to_string(stack) + " " + NAMES[seat] + " " + bits(s.push) + " " + bits(s.call[8]);
        }
    });
    for (auto& t : threads) t.join();
    puts("# Made by tools/push_fold.cpp. Stack in big blinds, seat, hands to push, hands the big blind calls with.");
    for (auto& l : lines) puts(l.c_str());
}
